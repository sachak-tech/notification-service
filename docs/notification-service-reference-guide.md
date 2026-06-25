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
