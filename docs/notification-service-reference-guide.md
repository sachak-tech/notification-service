# Notification Service Reference Guide

*SQS, Mailpit SMTP, Thymeleaf templates, delivery audit, and enterprise retry behavior*

Generated: 2026-06-02 20:10

| Note | Details |
| --- | --- |
| Purpose | This document explains the current notification-service implementation in simple English so future maintainers can understand what was built, why it exists, and how failures are handled. |

## 1. What This Service Does

The notification service receives event messages from AWS SQS, decides which notification rules match, renders a notification template with event data, sends the notification by channel, records audit data, and then decides whether the SQS message should be deleted or retried.

- SQS is the input queue. It carries raw JSON notification events.

- The orchestrator is the business workflow. It parses, checks idempotency, matches rules, renders templates, resolves recipients, sends, and audits.

- Thymeleaf is the template engine. It supports variables, conditions, loops, fallback expressions, and HTML escaping.

- Mailpit is the local SMTP target for email testing. SMTP runs on localhost:1025 and the inbox is at http://localhost:8025.

- The queue message is deleted only after processing succeeds, or after a non-retryable failure is safely audited.

## 2. High-Level Architecture

```
+--------------------+        +---------------------------+
| AWS SQS Queue      | -----> | SqsNotificationConsumer   |
| notification-queue |        | polls and receives JSON   |
+--------------------+        +-------------+-------------+
                                            |
                                            v
                              +-------------+-------------+
                              | NotificationOrchestrator  |
                              | business processing flow  |
                              +------+------+------+------+
                                     |      |      |
                                     v      v      v
                               Rules DB  Thymeleaf SMTP/Mailpit
                                     |      |      |
                                     v      v      v
                              Audit tables  Rendered email
```

## 3. Main Components

| Component | Main file | Simple explanation |
| --- | --- | --- |
| SQS config | SqsConfig.java, SqsProperties.java | Creates the AWS SQS client and reads queue URL, region, credentials, and polling settings. |
| SQS consumer | SqsNotificationConsumer.java | Polls SQS, sends each message body to the orchestrator, and deletes or keeps the message based on the result. |
| Publisher | NotificationEventPublisher.java | Development/test endpoint helper that publishes event JSON into SQS. |
| Orchestrator | NotificationOrchestrator.java | The heart of the service. It controls parsing, idempotency, rule matching, template rendering, sending, audit, and retry exceptions. |
| Template renderer | TemplateRenderService.java | Uses Thymeleaf SpringTemplateEngine to render subject/body templates stored in the database. |
| Email sender | EmailNotificationSender.java | Builds a MIME email and sends it using Spring JavaMailSender through Mailpit SMTP locally. |
| Audit service | DeliveryAuditService.java | Stores delivery status and delivery attempt details. |

## 4. End-to-End Success Flow

```
1. SqsNotificationConsumer polls SQS.
2. It receives a JSON message.
3. It calls notificationOrchestrator.process(message.body()).
4. The orchestrator parses JSON into CaseNotificationEvent.
5. It computes an idempotency key.
6. If the same event was already processed, it returns safely.
7. It finds active notification rules for eventType.
8. It checks each rule condition against the payload.
9. For each matching action:
   - resolve recipients
   - render subject/body using Thymeleaf
   - save a pending delivery row
   - send by email/SMS sender
   - record delivery attempt
10. If processing returns successfully, SqsNotificationConsumer deletes the SQS message.
```

## 5. SQS Delete and Retry Behavior

The most important enterprise rule is simple: delete only when the service is done with the message. If a mandatory delivery fails in a retryable way, do not delete it. SQS will make it visible again after the visibility timeout. If the queue has a DLQ configured, repeated failures move to the DLQ after maxReceiveCount.

| Scenario | What the code does | SQS result |
| --- | --- | --- |
| All processing succeeds | Consumer calls deleteMessage. | Message is removed from the queue. |
| Mandatory email has transient failure | Orchestrator throws RetryableNotificationException. | Consumer does not delete. SQS retries later. |
| Mandatory email has permanent failure | Orchestrator throws NonRetryableNotificationException after audit. | Consumer deletes to avoid a poison loop. |
| Optional delivery fails | Failure is audited but not escalated. | Message can still be deleted if mandatory work succeeded. |
| Invalid JSON payload | NonRetryableNotificationException. | Consumer deletes after logging; this is bad data, not a retry problem. |
| Template cannot render | NonRetryableNotificationException. | Consumer deletes after audit/logging; retrying the same broken template will not help. |
| No TO recipient for mandatory action | NonRetryableNotificationException. | Consumer deletes after marking delivery skipped/failed context. |

## 6. Retry Decision Diagram

```
                 +---------------------------+
                 | Process one SQS message   |
                 +-------------+-------------+
                               |
                               v
                    +----------+----------+
                    | Did processing pass?|
                    +----+------------+---+
                         |            |
                       yes            no
                         |            |
                         v            v
                  delete SQS   +------+------------------+
                  message      | What kind of failure?   |
                               +------+------------+-----+
                                      |            |
                              retryable       non-retryable
                                      |            |
                                      v            v
                              do not delete   commit audit and
                              SQS retries     delete SQS message
```

## 7. Exception Model

| Exception/result | Meaning | Handled where | Outcome |
| --- | --- | --- | --- |
| DeliveryResult.success | Provider accepted/sent the notification. | NotificationOrchestrator | Audit marked SENT; processing continues. |
| DeliveryResult.transientFailure | Temporary provider or network issue. | NotificationOrchestrator | Mandatory action throws RetryableNotificationException. |
| DeliveryResult.permanentFailure | Bad address, bad MIME, parse/config issue. | NotificationOrchestrator | Mandatory action throws NonRetryableNotificationException. |
| RetryableNotificationException | The message should be retried by SQS. | SqsNotificationConsumer | Message is not deleted. |
| NonRetryableNotificationException | Retrying same message will not fix it. | SqsNotificationConsumer | Message is deleted after committed audit/logging. |

## 8. Transaction Behavior

NotificationOrchestrator.process is transactional, with no rollback for NonRetryableNotificationException. This is intentional.

- Retryable failure: transaction rolls back. The SQS message remains and will be retried.

- Non-retryable failure: transaction commits audit/failure state. Then the consumer deletes the SQS message so bad data does not loop forever.

- Success: transaction commits normal request, delivery, and attempt rows. Then the consumer deletes the SQS message.

## 9. Thymeleaf Template Rendering

Templates are stored in database columns: subject_template and body_template. The code no longer does simple regex replacement. It uses Thymeleaf SpringTemplateEngine with string templates.

| Feature | Example | Purpose |
| --- | --- | --- |
| Variable replacement | [[${caseId}]] | Insert a payload value. |
| Fallback value | [[${assignedToName} ?: 'Team']] | Use Team if assignedToName is missing. |
| Condition | th:if="${overdue}" | Show content only when a condition is true. |
| Loop | th:each="risk : ${riskItems}" | Render a row/list item for each value. |
| HTML-safe text | th:text="${risk.name}" | Escapes user data to protect HTML email output. |
| Dynamic link | th:href="${portalUrl}" | Creates a URL from payload data. |

Important migration note: old templates like ${caseId} should be changed to Thymeleaf inline syntax [[${caseId}]].

## 10. Mailpit Email Setup

For local development, real email is not sent to the internet. The service sends SMTP mail to Mailpit. You can inspect the inbox in the browser.

```
SMTP host: localhost
SMTP port: 1025
Inbox UI : http://localhost:8025
From     : no-reply@cyphorn.local
```

## 11. AWS SQS Setup

The service uses the AWS SDK SQS client. It needs valid AWS credentials in the runtime environment.

```
Queue URL : https://sqs.ap-south-1.amazonaws.com/673611059894/notification-queue
Region    : ap-south-1
Option A:
export AWS_ACCESS_KEY_ID=your_key
export AWS_SECRET_ACCESS_KEY=your_secret
export AWS_REGION=ap-south-1
Option B:
export AWS_PROFILE=your_profile
```

If credentials are missing, the consumer logs one clear warning and does not spam the full AWS credential-provider stack trace on every poll.

## 12. Implemented Use Cases

- Publish a test event to SQS from POST /api/test/notifications/publish.

- Consume notification event JSON from SQS.

- Process database-driven notification rules and conditions.

- Render simple and complex Thymeleaf email templates.

- Send HTML email locally through Mailpit SMTP.

- Record notification request, delivery, and delivery attempt audit data.

- Avoid duplicate processing through an idempotency key.

- Retry mandatory transient failures through SQS visibility timeout and DLQ policy.

- Remove non-retryable poison messages after committing failure audit.

## 13. Important Files

| File | Why it matters |
| --- | --- |
| src/main/java/com/cyphorn/notification/consumer/SqsNotificationConsumer.java | SQS polling, delete-on-success, no-delete-on-retryable-failure. |
| src/main/java/com/cyphorn/notification/service/NotificationOrchestrator.java | Business workflow and retry/non-retry exception decisions. |
| src/main/java/com/cyphorn/notification/delivery/EmailNotificationSender.java | SMTP mail sending and transient/permanent mail failure classification. |
| src/main/java/com/cyphorn/notification/service/TemplateRenderService.java | Thymeleaf rendering for subject/body templates. |
| src/main/java/com/cyphorn/notification/model/DeliveryResult.java | Delivery success/failure result with failure type. |
| src/main/resources/db/complex-thymeleaf-notification-template.sql | Complex sample template with th:if, th:unless, th:each, and dynamic link. |
| src/test/java/com/cyphorn/notification/consumer/SqsNotificationConsumerTest.java | Tests SQS delete vs retry behavior. |
| src/test/java/com/cyphorn/notification/service/TemplateRenderServiceTest.java | Tests Thymeleaf rendering behavior. |

## 14. Example Test Payload

```
{
  "eventId": "evt-risk-2001",
  "sourceSystem": "case-service",
  "eventType": "CASE_RISK_ESCALATED",
  "correlationId": "corr-risk-2001",
  "caseId": "CASE-2001",
  "caseType": "COVENANT",
  "status": "ESCALATED",
  "riskRating": "HIGH",
  "assignedToName": "John",
  "assignedToEmail": "john@example.com",
  "riskOwnerEmail": "risk-owner@example.com",
  "slaDueAt": "2026-06-03 18:00 IST",
  "overdue": true,
  "portalUrl": "https://case-portal.local/cases/CASE-2001",
  "riskItems": [
    {"name": "Financial covenant breach", "severity": "High", "detail": "DSCR below threshold"},
    {"name": "Missing documents", "severity": "Medium", "detail": "Latest audited statement pending"}
  ],
  "requiredActions": [
    "Review covenant waiver request",
    "Upload latest financial statements",
    "Add manager comment"
  ]
}
```

## 15. Operational Notes

- Configure the SQS queue with a DLQ redrive policy. Without DLQ, retryable failures can reappear forever.

- Set maxReceiveCount based on business tolerance. A common starting point is 3 to 5 receives.

- Monitor DLQ depth, failed delivery counts, and missing credentials warnings.

- Treat template approval as a controlled process. Broken approved templates can cause non-retryable failures.

- Keep idempotency behavior in mind. Reusing the same eventId means the service treats the message as already processed.

- For real production email, replace Mailpit SMTP settings with your enterprise SMTP/provider configuration.

## 16. Quick Mental Model

| Note | Details |
| --- | --- |
| One sentence | SQS gives us durable input, the orchestrator decides what to send, Thymeleaf creates the message, Mailpit catches local email, audit records what happened, and exceptions decide whether SQS should retry or remove the message. |

## 17. Project Reconstruction Specification

This section is intentionally more detailed than a normal human-facing guide. It records the packages, classes, database tables, configuration keys, and runtime behavior needed to recreate the project from the documentation.

### 17.1 Build and Runtime Stack

| Item | Value |
| --- | --- |
| Build tool | Maven wrapper (`mvnw`, `mvnw.cmd`) |
| Spring Boot parent | `org.springframework.boot:spring-boot-starter-parent:4.0.6` |
| Group/artifact/version | `com.cyphorn:notification-service:0.0.1-SNAPSHOT` |
| Java version | `25` |
| AWS SDK BOM | `software.amazon.awssdk:bom:2.25.70` |
| Springdoc version | `3.0.3` |
| Runtime database | PostgreSQL |
| Test database | H2 in PostgreSQL compatibility mode |
| Local email target | Mailpit SMTP on `localhost:1025`; inbox UI at `http://localhost:8025` |

Main dependencies:

| Dependency | Purpose |
| --- | --- |
| `spring-boot-starter-data-jpa` | JPA entities and repositories |
| `software.amazon.awssdk:sqs` | AWS SQS client, receive, delete, and send message APIs |
| `spring-boot-starter-mail` | SMTP and `JavaMailSender` |
| `spring-boot-starter-thymeleaf` | Thymeleaf template rendering |
| `spring-boot-starter-webmvc` | REST controller and Spring MVC |
| `jackson-databind` | JSON parse/serialize and event-to-map conversion |
| `springdoc-openapi-starter-webmvc-ui` | Swagger/OpenAPI docs |
| `postgresql` | Runtime JDBC driver |
| `spring-boot-starter-data-jpa-test`, `spring-boot-starter-webmvc-test`, `h2` | Tests |

### 17.2 Source Tree

```text
src/main/java/com/cyphorn/notification/
  NotificationServiceApplication.java
  config/
    JacksonConfig.java
    OpenApiConfig.java
    SqsConfig.java
    SqsProperties.java
    ThymeleafTemplateConfig.java
  consumer/
    SqsNotificationConsumer.java
  controller/
    NotificationTestController.java
  delivery/
    EmailNotificationSender.java
    LoggingEmailNotificationSender.java
    NotificationSender.java
    NotificationSenderRegistry.java
    SmsNotificationSender.java
  entity/
    DeliveryProvider.java
    NotificationAction.java
    NotificationChannel.java
    NotificationDelivery.java
    NotificationDeliveryAttempt.java
    NotificationEventType.java
    NotificationRecipient.java
    NotificationRequest.java
    NotificationRule.java
    NotificationRuleCondition.java
    NotificationTemplate.java
    NotificationTemplateVersion.java
  enums/
    ChannelCode.java
    ConditionOperator.java
    ContentType.java
    DeliveryStatus.java
    RecipientRole.java
    RecipientType.java
    RequestStatus.java
    ValueType.java
  exception/
    NonRetryableNotificationException.java
    RetryableNotificationException.java
  model/
    CaseNotificationEvent.java
    DeliveryFailureType.java
    DeliveryResult.java
    PublishNotificationResponse.java
    RecipientGroup.java
    RenderedNotification.java
  publisher/
    NotificationEventPublisher.java
  repository/
    DeliveryProviderRepository.java
    NotificationActionRepository.java
    NotificationChannelRepository.java
    NotificationDeliveryAttemptRepository.java
    NotificationDeliveryRepository.java
    NotificationEventTypeRepository.java
    NotificationRecipientRepository.java
    NotificationRequestRepository.java
    NotificationRuleRepository.java
    NotificationTemplateRepository.java
    NotificationTemplateVersionRepository.java
  service/
    DeliveryAuditService.java
    EventPayloadService.java
    NotificationOrchestrator.java
    NotificationRuleEngine.java
    RecipientResolver.java
    TemplateRenderService.java
```

Resources:

| File | Purpose |
| --- | --- |
| `src/main/resources/application.yaml` | Runtime Spring, DB, mail, SQS, delivery, and Swagger config |
| `src/main/resources/db/sample-notification-config.sql` | Sample `CASE_STATUS_CHANGED` notification setup for email and SMS |
| `src/main/resources/db/complex-thymeleaf-notification-template.sql` | More advanced `CASE_RISK_ESCALATED` email template and rule setup |
| `src/test/resources/application.yaml` | H2 test profile, disables SQS and real email |
| `.env.example` | Expected local environment variables |

Test source tree:

```text
src/test/java/com/cyphorn/notification/
  NotificationServiceApplicationTests.java
  consumer/
    SqsNotificationConsumerTest.java
  service/
    TemplateRenderServiceTest.java
```

### 17.3 Application Configuration

`application.yaml` imports `optional:file:.env[.properties]`.

Runtime Spring settings:

| Key | Value/meaning |
| --- | --- |
| `spring.application.name` | `notification-service` |
| `spring.datasource.url` | `${DB_URL}` |
| `spring.datasource.username` | `${DB_USERNAME}` |
| `spring.datasource.password` | `${DB_PASSWORD}` |
| `spring.datasource.driver-class-name` | `org.postgresql.Driver` |
| `spring.jpa.hibernate.ddl-auto` | `update` |
| `spring.jpa.show-sql` | `true` |
| `spring.jpa.properties.hibernate.dialect` | `org.hibernate.dialect.PostgreSQLDialect` |
| `spring.mail.host` | `localhost` |
| `spring.mail.port` | `1025` |
| `spring.mail.properties.mail.smtp.auth` | `false` |
| `spring.mail.properties.mail.smtp.starttls.enable` | `false` |
| `spring.thymeleaf.check-template-location` | `false` |

Notification settings:

| Key | Env source/default | Used by |
| --- | --- | --- |
| `notification.sqs.enabled` | `${NOTIFICATION_SQS_ENABLED}` | Enables/disables SQS config, consumer, publisher, and test controller |
| `notification.sqs.queue-url` | `${AWS_SQS_QUEUE_URL}` | SQS receive/delete/send target |
| `notification.sqs.region` | `${AWS_REGION}` | AWS region, default in `SqsProperties` is `ap-south-1` |
| `notification.sqs.access-key` | `${AWS_ACCESS_KEY_ID}` | Static AWS credentials |
| `notification.sqs.secret-key` | `${AWS_SECRET_ACCESS_KEY}` | Static AWS credentials |
| `notification.sqs.session-token` | `${AWS_SESSION_TOKEN:}` | Optional session credentials |
| `notification.sqs.profile-name` | `${AWS_PROFILE:}` | Optional local profile credentials |
| `notification.sqs.max-messages` | `${SQS_MAX_MESSAGES}` | `ReceiveMessageRequest.maxNumberOfMessages` |
| `notification.sqs.wait-time-seconds` | `${SQS_WAIT_TIME_SECONDS}` | Long polling wait time |
| `notification.sqs.visibility-timeout-seconds` | `${SQS_VISIBILITY_TIMEOUT_SECONDS}` | Message visibility timeout |
| `notification.sqs.poll-delay-ms` | `${SQS_POLL_DELAY_MS}` | `@Scheduled(fixedDelayString)`; not a field on `SqsProperties` |
| `notification.delivery.email.enabled` | `true` in main config, `false` in tests | Chooses real SMTP sender vs logging email sender |
| `notification.delivery.email.from` | `no-reply@cyphorn.local` | Email `From` address |

Springdoc settings:

| Key | Value |
| --- | --- |
| `springdoc.api-docs.path` | `/v3/api-docs` |
| `springdoc.swagger-ui.path` | `/swagger-ui.html` |
| `springdoc.swagger-ui.display-request-duration` | `true` |
| `springdoc.swagger-ui.operations-sorter` | `method` |
| `springdoc.swagger-ui.tags-sorter` | `alpha` |

`.env.example` values:

```properties
DB_URL=jdbc:postgresql://localhost:5432/notification
DB_USERNAME=sachak
DB_PASSWORD=
NOTIFICATION_SQS_ENABLED=true
AWS_SQS_QUEUE_URL=https://sqs.ap-south-1.amazonaws.com/673611059894/notification-queue
AWS_REGION=ap-south-1
AWS_ACCESS_KEY_ID=
AWS_SECRET_ACCESS_KEY=
AWS_SESSION_TOKEN=
AWS_PROFILE=
SQS_MAX_MESSAGES=10
SQS_WAIT_TIME_SECONDS=10
SQS_VISIBILITY_TIMEOUT_SECONDS=30
SQS_POLL_DELAY_MS=5000
```

### 17.4 Configuration Classes

| Class | Package | Bean/config behavior |
| --- | --- | --- |
| `NotificationServiceApplication` | `com.cyphorn.notification` | Standard `@SpringBootApplication`; runs `SpringApplication.run(...)`. |
| `JacksonConfig` | `config` | Defines a plain `ObjectMapper` bean. No JavaTime module or custom config is added. |
| `OpenApiConfig` | `config` | Defines OpenAPI title, description, version `v1`, contact, local server, tag, external docs, and a `GroupedOpenApi` named `notification-service-v1` scanning `com.cyphorn.notification.controller` and matching `/api/**`. |
| `SqsProperties` | `config` | `@ConfigurationProperties(prefix = "notification.sqs")`; fields are queue URL, region, access key, secret key, session token, profile name, max messages, wait seconds, and visibility timeout seconds. Defaults: region `ap-south-1`, max messages `10`, wait time `10`, visibility timeout `30`. |
| `SqsConfig` | `config` | `@Configuration`, `@EnableScheduling`, `@EnableConfigurationProperties(SqsProperties.class)`, conditional on `notification.sqs.enabled=true` with `matchIfMissing=true`. Builds an AWS `SqsClient`. Credential order is static access/secret plus optional session token, then named profile, then default provider chain. |
| `ThymeleafTemplateConfig` | `config` | Creates `textTemplateEngine` and `htmlTemplateEngine`. Both use `StringTemplateResolver`, cache disabled. Text uses `TemplateMode.TEXT`; HTML uses `TemplateMode.HTML`. |

### 17.5 Enum Values

| Enum | Values |
| --- | --- |
| `ChannelCode` | `EMAIL`, `SMS`, `WHATSAPP`, `PUSH`, `TEAMS` |
| `ConditionOperator` | `EQUALS`, `NOT_EQUALS`, `IN`, `NOT_IN`, `EXISTS`, `NOT_EXISTS` |
| `ContentType` | `HTML`, `TEXT`, `JSON` |
| `DeliveryStatus` | `PENDING`, `SENT`, `FAILED`, `SKIPPED` |
| `RecipientRole` | `TO`, `CC`, `BCC`, `REPLY_TO` |
| `RecipientType` | `EVENT_FIELD`, `STATIC_EMAIL`, `STATIC_PHONE`, `USER_ROLE`, `GROUP`, `DL`, `EXPRESSION` |
| `RequestStatus` | `RECEIVED`, `PROCESSED`, `FAILED`, `DUPLICATE` |
| `ValueType` | `STRING`, `NUMBER`, `BOOLEAN`, `JSON` |
| `DeliveryFailureType` | `TRANSIENT`, `PERMANENT` |

### 17.6 Database Tables and Entity Structure

Hibernate creates/updates the schema from JPA annotations. All entities use `@GeneratedValue(strategy = GenerationType.IDENTITY)` for `id`.

#### Configuration tables

| Table | Entity | Columns and relationships |
| --- | --- | --- |
| `notification_event_type` | `NotificationEventType` | `id`; `event_code` unique not null length 100; `description` length 500; `active` not null default true. |
| `notification_channel` | `NotificationChannel` | `id`; `channel_code` enum string unique not null length 40; `active` not null default true. |
| `delivery_provider` | `DeliveryProvider` | `id`; many-to-one `channel_id` to `notification_channel`; `provider_code` not null length 80; `provider_name` not null length 160; `priority` not null default 100; `active` not null default true. |
| `notification_template` | `NotificationTemplate` | `id`; `template_code` unique not null length 120; `template_name` not null length 200; many-to-one `channel_id`; `active` not null default true. |
| `notification_template_version` | `NotificationTemplateVersion` | `id`; many-to-one `template_id`; `version_no` not null; `subject_template` text; `body_template` text not null; `content_type` enum string not null length 40 default `TEXT`; `language_code` not null length 20 default `en`; `active` default true; `approved` default true; `effective_from`; `effective_to`. |
| `notification_rule` | `NotificationRule` | `id`; many-to-one `event_type_id`; `rule_code` unique not null length 120; `rule_name` not null length 200; `tenant_code` length 80; `priority` not null default 100; `active` default true; `effective_from`; `effective_to`; one-to-many `conditions`; one-to-many `actions`. |
| `notification_rule_condition` | `NotificationRuleCondition` | `id`; many-to-one `rule_id`; `field_name` not null length 120; `operator` enum string not null length 40; `field_value` text; `value_type` enum string not null length 40 default `STRING`. |
| `notification_action` | `NotificationAction` | `id`; many-to-one `rule_id`; many-to-one `channel_id`; many-to-one `template_version_id`; optional many-to-one `provider_id`; `action_code` not null length 120; `priority` default 100; `mandatory` default true; `active` default true; one-to-many `recipients`. |
| `notification_recipient` | `NotificationRecipient` | `id`; many-to-one `action_id`; `recipient_type` enum string not null length 40; `recipient_role` enum string not null length 40; `recipient_value` not null length 500; `active` default true. |

#### Runtime audit tables

| Table | Entity | Columns and relationships |
| --- | --- | --- |
| `notification_request` | `NotificationRequest` | `id`; `event_id` length 120; `source_system` length 120; `event_type` not null length 100; `correlation_id` length 120; `idempotency_key` unique not null length 200; `payload_json` text not null; `status` enum string not null length 40 default `RECEIVED`; `received_at` not null default `Instant.now()`. |
| `notification_delivery` | `NotificationDelivery` | `id`; many-to-one `request_id`; many-to-one `action_id`; `channel_code` not null length 40; `provider_code` length 80; `recipient_to` text; `recipient_cc` text; `recipient_bcc` text; `subject` text; `body` text not null; `status` enum string not null length 40 default `PENDING`; `error_code` length 120; `error_message` text; `created_at` not null default `Instant.now()`; `sent_at`. |
| `notification_delivery_attempt` | `NotificationDeliveryAttempt` | `id`; many-to-one `delivery_id`; `attempt_no` not null; `provider_code` length 80; `status` enum string not null length 40; `request_payload` text; `response_payload` text; `error_message` text; `attempted_at` not null default `Instant.now()`. |

Relationship summary:

```text
notification_event_type 1 -> many notification_rule
notification_channel 1 -> many delivery_provider
notification_channel 1 -> many notification_template
notification_channel 1 -> many notification_action
notification_template 1 -> many notification_template_version
notification_rule 1 -> many notification_rule_condition
notification_rule 1 -> many notification_action
notification_action 1 -> many notification_recipient
notification_action 1 -> many notification_delivery
notification_request 1 -> many notification_delivery
notification_delivery 1 -> many notification_delivery_attempt
```

### 17.7 Repository Contracts

| Repository | Extends | Custom methods |
| --- | --- | --- |
| `DeliveryProviderRepository` | `JpaRepository<DeliveryProvider, Long>` | `findFirstByChannelChannelCodeAndActiveTrueOrderByPriorityAsc(ChannelCode channelCode)` |
| `NotificationActionRepository` | `JpaRepository<NotificationAction, Long>` | None |
| `NotificationChannelRepository` | `JpaRepository<NotificationChannel, Long>` | `findByChannelCodeAndActiveTrue(ChannelCode channelCode)` |
| `NotificationDeliveryAttemptRepository` | `JpaRepository<NotificationDeliveryAttempt, Long>` | None |
| `NotificationDeliveryRepository` | `JpaRepository<NotificationDelivery, Long>` | None |
| `NotificationEventTypeRepository` | `JpaRepository<NotificationEventType, Long>` | `findByEventCodeAndActiveTrue(String eventCode)` |
| `NotificationRecipientRepository` | `JpaRepository<NotificationRecipient, Long>` | None |
| `NotificationRequestRepository` | `JpaRepository<NotificationRequest, Long>` | `existsByIdempotencyKey(String idempotencyKey)`, `findByIdempotencyKey(String idempotencyKey)` |
| `NotificationRuleRepository` | `JpaRepository<NotificationRule, Long>` | `findActiveRulesForEvent(String eventCode, Instant now)` using JPQL filters on event code, active rule/event, effective date range, ordered by priority ascending. |
| `NotificationTemplateRepository` | `JpaRepository<NotificationTemplate, Long>` | `findByTemplateCodeAndActiveTrue(String templateCode)` |
| `NotificationTemplateVersionRepository` | `JpaRepository<NotificationTemplateVersion, Long>` | `findByTemplateTemplateCodeAndActiveTrueAndApprovedTrueOrderByVersionNoDesc(String templateCode)` |

### 17.8 Model Classes

| Class | Type | Fields/behavior |
| --- | --- | --- |
| `CaseNotificationEvent` | POJO | Fixed fields: `eventId`, `sourceSystem`, `eventType`, `correlationId`, `caseId`, `caseType`, `status`, `assignedToName`, `assignedToEmail`, `assignedToPhone`. Also has `additionalFields: Map<String,Object>` with `@JsonAnyGetter` and `@JsonAnySetter`, so unknown JSON fields are retained and exposed to rules/templates. Swagger `@Schema` annotations document the fixed fields. |
| `PublishNotificationResponse` | record | `queueUrl`, `key`, `messageId`, `sequenceNumber`, `status`; returned by test publish endpoint. |
| `DeliveryResult` | record | `success`, `providerResponse`, `errorMessage`, `failureType`. Static factories: `success`, `failure` aliasing transient failure, `transientFailure`, `permanentFailure`. Method `retryableFailure()` returns true only for unsuccessful transient failures. |
| `RecipientGroup` | POJO | Mutable lists for `to`, `cc`, `bcc`, and `replyTo`. |
| `RenderedNotification` | record | `subject`, `body`. |

Exception classes:

| Class | Meaning |
| --- | --- |
| `RetryableNotificationException` | Runtime exception indicating SQS should retry by leaving the message undeleted. |
| `NonRetryableNotificationException` | Runtime exception indicating the payload/config problem should not be retried; consumer deletes the message after logging/audit. |

### 17.9 Service Behavior

#### `EventPayloadService`

| Method | Behavior |
| --- | --- |
| `parse(String payload)` | Parses raw JSON into `CaseNotificationEvent` using `ObjectMapper.readValue`; wraps parse failure as `IllegalArgumentException`. |
| `toJson(CaseNotificationEvent event)` | Serializes event using `ObjectMapper.writeValueAsString`; wraps failure as `IllegalArgumentException`. |
| `toMap(CaseNotificationEvent event)` | Uses `objectMapper.convertValue(event, LinkedHashMap.class)`, then overlays `event.getAdditionalFields()`. Additional event fields are available to conditions and Thymeleaf templates. |
| `idempotencyKey(CaseNotificationEvent event)` | If `eventId` has text, returns `eventId`. Otherwise returns `sourceSystem:eventType:caseId:caseType:status`, using blank strings for nulls. |

#### `NotificationRuleEngine`

| Method | Behavior |
| --- | --- |
| `findMatchingRules(String eventType, Map<String,Object> payload)` | Loads active/effective rules for the event type at `Instant.now()`, then filters them with `matchesAllConditions`. |
| `matchesAllConditions(NotificationRule rule, Map<String,Object> payload)` | Current code uses `anyMatch`, so a rule matches if any condition matches. The method name says all conditions, but the implemented behavior is any condition. Preserve this if recreating the current project exactly. |
| `matches(NotificationRuleCondition condition, Map<String,Object> payload)` | Supports `EXISTS`, `NOT_EXISTS`, `EQUALS`, `NOT_EQUALS`, `IN`, `NOT_IN`. Values are normalized with `toString().trim().toUpperCase()`. `IN` and `NOT_IN` split expected values by comma. |

#### `RecipientResolver`

| Recipient type | Current behavior |
| --- | --- |
| `EVENT_FIELD` | Looks up `recipient_value` as a key in the payload map. |
| `STATIC_EMAIL`, `STATIC_PHONE`, `DL` | Uses `recipient_value` directly. |
| `USER_ROLE`, `GROUP`, `EXPRESSION` | Throws `UnsupportedOperationException`; not implemented yet. |

Recipient roles are added into `RecipientGroup.to`, `cc`, `bcc`, or `replyTo`. Blank/null resolved values are ignored.

#### `TemplateRenderService`

| Step | Behavior |
| --- | --- |
| Subject rendering | Renders `subject_template` with the text template engine. Null subject stays null. |
| Body rendering | Uses HTML engine only when `content_type == HTML`; otherwise uses text engine. |
| Error handling | Thymeleaf `TemplateProcessingException` is converted to `IllegalArgumentException`. |
| Template source | Database strings only; `StringTemplateResolver` is used, not filesystem templates. |

#### `DeliveryAuditService`

| Method | Behavior |
| --- | --- |
| `savePending(NotificationDelivery delivery)` | Saves and returns a pending delivery. |
| `recordAttempt(NotificationDelivery delivery, DeliveryResult result, String providerCode)` | Sets delivery status to `SENT` or `FAILED`; sets provider code; sets `sentAt` on success or `errorMessage` on failure; saves delivery; creates one `NotificationDeliveryAttempt` with `attemptNo = 1`, response payload from `providerResponse`, error from `errorMessage`, and same status/provider. |

#### `NotificationOrchestrator`

`process(String rawPayload)` is annotated with `@Transactional(noRollbackFor = NonRetryableNotificationException.class)`.

Algorithm:

```text
1. Parse raw JSON into CaseNotificationEvent.
2. If parse fails, throw NonRetryableNotificationException.
3. If eventType is blank, set it to CASE_STATUS_CHANGED.
4. Compute idempotency key.
5. If a request already exists for the key, return without changing state.
6. Create NotificationRequest with event metadata, idempotency key, payload JSON, status RECEIVED.
7. Convert event to payload map.
8. Find matching notification rules.
9. For each matching rule, process active actions sorted by action priority.
10. If all actions complete, set request status PROCESSED.
11. If a runtime exception occurs, set request status FAILED, rethrow, and save request in finally.
```

Action processing:

```text
1. Read action.channel.channelCode.
2. Resolve recipients from action.recipients and payload.
3. Render template version subject/body.
4. Create NotificationDelivery with request, action, channel code, provider code, recipients, subject, body.
5. If no TO recipients:
   - set delivery status SKIPPED
   - set error message "No TO recipient resolved"
   - save delivery
   - if action is mandatory, throw NonRetryableNotificationException
   - otherwise return
6. Save pending delivery.
7. Get sender from NotificationSenderRegistry.
8. If no sender is registered:
   - record permanent failure attempt
   - if action is mandatory, throw NonRetryableNotificationException
   - otherwise return
9. Send notification.
10. Record delivery attempt.
11. If result failed and action is mandatory:
   - transient failure -> RetryableNotificationException
   - permanent failure -> NonRetryableNotificationException
12. Optional action failures are audited but not escalated.
```

### 17.10 Delivery Layer

| Class | Behavior |
| --- | --- |
| `NotificationSender` | Interface with `ChannelCode channel()` and `DeliveryResult send(String subject, String body, RecipientGroup recipients)`. |
| `NotificationSenderRegistry` | Constructor receives all `NotificationSender` beans, stores them in `EnumMap<ChannelCode, NotificationSender>`. `get(channel)` throws `UnsupportedOperationException` if missing. |
| `EmailNotificationSender` | Active when `notification.delivery.email.enabled=true`. Uses `JavaMailSender`, `MimeMessage`, and `MimeMessageHelper`. Sets from address, TO/CC/BCC, first reply-to only, subject defaulting to empty string when null, and sends body as HTML with `helper.setText(body, true)`. `MessagingException` and `MailParseException` are permanent failures; other `MailException` is transient. |
| `LoggingEmailNotificationSender` | Active when `notification.delivery.email.enabled=false` or missing. Logs recipients/subject and returns success `"Email logged only"`. |
| `SmsNotificationSender` | Always registered. Placeholder logger for SMS recipients; returns success `"SMS logged only"`. |

Important sender behavior: because both real email and logging email claim `ChannelCode.EMAIL`, only one should be active at a time. The conditional annotations are designed to make that happen.

### 17.11 SQS Consumer, Publisher, and API

SQS components are conditional on `notification.sqs.enabled=true` with `matchIfMissing=true`.

#### Consumer

`SqsNotificationConsumer` is a scheduled component.

| Detail | Value |
| --- | --- |
| Schedule | `@Scheduled(fixedDelayString = "${notification.sqs.poll-delay-ms:5000}")` |
| Receive request fields | queue URL, max number of messages, wait time seconds, visibility timeout seconds |
| Success | Calls `notificationOrchestrator.process(message.body())`, then deletes the message |
| Non-retryable failure | Logs error, deletes message |
| Retryable/runtime failure | Logs error, does not delete message |
| Missing AWS credentials | Logs one warning, then later failures at debug level |

Delete request uses the configured queue URL and the SQS message receipt handle.

#### Publisher

`NotificationEventPublisher.publish(CaseNotificationEvent event)`:

```text
1. Serialize event to JSON.
2. Use caseId as the SQS notification key when present; otherwise use EventPayloadService.idempotencyKey(event).
3. Send SQS message with queue URL, message body, and message attribute notificationKey={String key}.
4. Return PublishNotificationResponse with queueUrl, key, messageId, sequenceNumber, and status PUBLISHED.
5. Wrap publish failures as IllegalStateException("SQS publish failed", ex).
```

#### REST endpoint

| Item | Value |
| --- | --- |
| Controller | `NotificationTestController` |
| Base path | `/api/test/notifications` |
| Endpoint | `POST /api/test/notifications/publish` |
| Response status | `202 ACCEPTED` |
| Request body | `CaseNotificationEvent` JSON |
| Response body | `PublishNotificationResponse` |
| Swagger tag | `Notification Test Publisher` |

Example request:

```json
{
  "eventId": "evt-1001",
  "sourceSystem": "case-service",
  "eventType": "CASE_STATUS_CHANGED",
  "correlationId": "corr-1001",
  "caseId": "CASE-1001",
  "caseType": "COVENANT",
  "status": "OPEN",
  "assignedToName": "John",
  "assignedToEmail": "john@example.com",
  "assignedToPhone": "+919999999999"
}
```

### 17.12 Seed SQL Details

#### `sample-notification-config.sql`

This script assumes Hibernate already created the schema.

Inserted setup:

| Area | Rows |
| --- | --- |
| Event type | `CASE_STATUS_CHANGED` |
| Channels | `EMAIL`, `SMS` |
| Providers | `LOG_EMAIL` for email, `LOG_SMS` for SMS |
| Templates | `COVENANT_OPEN_EMAIL`, `COVENANT_OPEN_SMS` |
| Template versions | Email HTML with subject `Covenant case [[${caseId}]] is [[${status}]]`; SMS text body |
| Rule | `COVENANT_OPEN_NOTIFICATION`, priority 10 |
| Conditions | `caseType EQUALS COVENANT`, `status EQUALS OPEN` |
| Actions | Mandatory email action `SEND_COVENANT_OPEN_EMAIL`, optional SMS action `SEND_COVENANT_OPEN_SMS` |
| Recipients | Email TO from `assignedToEmail`; email CC `covenant-dl@example.com`; email BCC `compliance-audit@example.com`; SMS TO from `assignedToPhone` |

#### `complex-thymeleaf-notification-template.sql`

This script uses `begin`/`commit` and `where not exists` guards for idempotent inserts.

Inserted setup:

| Area | Rows |
| --- | --- |
| Event type | `CASE_RISK_ESCALATED` |
| Channel | `EMAIL` |
| Provider | `SMTP_MAILPIT` |
| Template | `CASE_RISK_ESCALATION_EMAIL` |
| Template version | Rich HTML email with inline Thymeleaf expressions, `th:if`, `th:unless`, `th:each`, dynamic link, fallback expressions, and HTML table sections |
| Rule | `CASE_RISK_ESCALATION_EMAIL_RULE`, priority 5 |
| Conditions | `caseType EQUALS COVENANT`; `riskRating IN HIGH,CRITICAL` |
| Action | Mandatory email action `SEND_CASE_RISK_ESCALATION_EMAIL` |
| Recipients | TO from `assignedToEmail`; CC from `riskOwnerEmail`; CC static DL `risk-operations@example.com`; BCC `compliance-audit@example.com` |

Expected payload fields include `riskRating`, `riskOwnerEmail`, `slaDueAt`, `overdue`, `portalUrl`, `riskItems`, and `requiredActions`; these are accepted through `CaseNotificationEvent.additionalFields`.

### 17.13 Tests

| Test class | Coverage |
| --- | --- |
| `NotificationServiceApplicationTests` | `@SpringBootTest` context loads. |
| `SqsNotificationConsumerTest` | Uses a dynamic proxy `SqsClient` and a test subclass of `NotificationOrchestrator`. Verifies: successful processing deletes the message; retryable failure does not delete; non-retryable failure deletes. |
| `TemplateRenderServiceTest` | Instantiates `ThymeleafTemplateConfig` and `TemplateRenderService` directly. Verifies HTML rendering, escaping `<Admin>` to `&lt;Admin&gt;`, `th:if`, `th:each`, and text template rendering. |

Test configuration:

| Key | Value |
| --- | --- |
| `spring.datasource.url` | `jdbc:h2:mem:notification_service;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1` |
| `spring.jpa.hibernate.ddl-auto` | `create-drop` |
| `notification.sqs.enabled` | `false` |
| `notification.delivery.email.enabled` | `false` |

### 17.14 Exact Behavioral Notes and Current Limitations

- Rule matching currently uses `anyMatch` across conditions, not all conditions. The method is named `matchesAllConditions`, but the implemented behavior is "at least one condition matches."
- `ValueType` is stored but not used for typed comparisons. Rule values are compared as uppercase trimmed strings.
- `NotificationTemplateVersion.effectiveFrom` and `effectiveTo` exist but are not used by the renderer or action processing. Rules do use effective dates.
- `NotificationTemplateVersionRepository` exists but the orchestrator uses the template version already attached to each action.
- `DeliveryProviderRepository`, `NotificationChannelRepository`, `NotificationEventTypeRepository`, and `NotificationTemplateRepository` include lookup methods, but the current orchestrator path is mostly driven by the `NotificationRule` object graph.
- `NotificationDeliveryAttempt.attemptNo` is always written as `1`; there is no database-level attempt counter lookup in the current code.
- `DeliveryResult.failure(String)` exists as an alias for transient failure.
- `NotificationRequest.status` can be `DUPLICATE`, but duplicate processing currently returns early without creating/updating a duplicate request record.
- Email sending always calls `helper.setText(body, true)`, so the real email sender treats all email bodies as HTML even if the template content type is `TEXT`.
- `error_code` exists on `notification_delivery`, but the current code only sets `error_message`.
- `request_payload` exists on `notification_delivery_attempt`, but the current code does not populate it.
- `SMS` sending is a placeholder that logs only and returns success.
- `WHATSAPP`, `PUSH`, and `TEAMS` enum values have no sender implementation, so mandatory actions for those channels become non-retryable failures unless a sender is added.
- `USER_ROLE`, `GROUP`, and `EXPRESSION` recipient types are declared but not implemented.
- If SQS polling is enabled but AWS credentials are missing, the consumer logs one warning and avoids repeating the full credentials stack trace on every poll.

### 17.15 Recreate-the-Project Checklist

To recreate the service as it exists now:

1. Create a Spring Boot 4.0.6 Maven project with Java 25 and the dependencies listed in section 17.1.
2. Use package root `com.cyphorn.notification`.
3. Add the config classes exactly as described: plain Jackson mapper, OpenAPI group, SQS conditional config/properties, and two Thymeleaf string template engines.
4. Add all enums and model classes from sections 17.5 and 17.8.
5. Add all JPA entities and relationships from section 17.6 with identity IDs, enum-string columns, lazy many-to-one relationships, and cascade/orphan-removal one-to-many relationships on rules/actions.
6. Add repositories and custom query methods from section 17.7.
7. Add services with the exact behavior from section 17.9, including current quirks.
8. Add delivery senders and sender registry from section 17.10.
9. Add SQS consumer, publisher, and REST test controller from section 17.11.
10. Add `application.yaml`, test `application.yaml`, `.env.example`, and both SQL scripts with the values summarized above.
11. Add tests from section 17.13 to lock down SQS delete/retry behavior and Thymeleaf rendering.
