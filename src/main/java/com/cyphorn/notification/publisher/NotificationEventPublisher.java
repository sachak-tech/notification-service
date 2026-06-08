package com.cyphorn.notification.publisher;

import com.cyphorn.notification.model.CaseNotificationEvent;
import com.cyphorn.notification.model.PublishNotificationResponse;
import com.cyphorn.notification.config.SqsProperties;
import com.cyphorn.notification.service.EventPayloadService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

@Service
@ConditionalOnProperty(name = "notification.sqs.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationEventPublisher {

    private final SqsClient sqsClient;
    private final SqsProperties sqsProperties;
    private final EventPayloadService eventPayloadService;

    public NotificationEventPublisher(SqsClient sqsClient,
                                      SqsProperties sqsProperties,
                                      EventPayloadService eventPayloadService) {
        this.sqsClient = sqsClient;
        this.sqsProperties = sqsProperties;
        this.eventPayloadService = eventPayloadService;
    }

    public PublishNotificationResponse publish(CaseNotificationEvent event) {
        String payload = eventPayloadService.toJson(event);
        String key = event.getCaseId() == null || event.getCaseId().isBlank()
                ? eventPayloadService.idempotencyKey(event)
                : event.getCaseId();
        try {
            SendMessageResponse response = sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(sqsProperties.getQueueUrl())
                    .messageBody(payload)
                    .messageAttributes(Map.of(
                            "notificationKey", MessageAttributeValue.builder()
                                    .dataType("String")
                                    .stringValue(key)
                                    .build()))
                    .build());
            return new PublishNotificationResponse(
                    sqsProperties.getQueueUrl(),
                    key,
                    response.messageId(),
                    response.sequenceNumber(),
                    "PUBLISHED"
            );
        } catch (RuntimeException ex) {
            throw new IllegalStateException("SQS publish failed", ex);
        }
    }
}
