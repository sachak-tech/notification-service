package com.cyphorn.notification.consumer;

import com.cyphorn.notification.config.SqsProperties;
import com.cyphorn.notification.exception.NonRetryableNotificationException;
import com.cyphorn.notification.service.NotificationOrchestrator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

@Component
@ConditionalOnProperty(name = "notification.sqs.enabled", havingValue = "true", matchIfMissing = true)
public class SqsNotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(SqsNotificationConsumer.class);

    private final SqsClient sqsClient;
    private final SqsProperties sqsProperties;
    private final NotificationOrchestrator notificationOrchestrator;
    private boolean clientWarningLogged;

    public SqsNotificationConsumer(SqsClient sqsClient,
                                   SqsProperties sqsProperties,
                                   NotificationOrchestrator notificationOrchestrator) {
        this.sqsClient = sqsClient;
        this.sqsProperties = sqsProperties;
        this.notificationOrchestrator = notificationOrchestrator;
    }

    @Scheduled(fixedDelayString = "${notification.sqs.poll-delay-ms:5000}")
    public void consume() {
        try {
            ReceiveMessageRequest request = ReceiveMessageRequest.builder()
                    .queueUrl(sqsProperties.getQueueUrl())
                    .maxNumberOfMessages(sqsProperties.getMaxMessages())
                    .waitTimeSeconds(sqsProperties.getWaitTimeSeconds())
                    .visibilityTimeout(sqsProperties.getVisibilityTimeoutSeconds())
                    .build();
            List<Message> messages = sqsClient.receiveMessage(request).messages();
            messages.forEach(this::processMessage);
        } catch (SdkClientException ex) {
            logClientWarning(ex);
        } catch (RuntimeException ex) {
            log.error("Unable to receive notification events from SQS queue {}", sqsProperties.getQueueUrl(), ex);
        }
    }

    private void logClientWarning(SdkClientException ex) {
        if (clientWarningLogged) {
            log.debug("Unable to receive notification events from SQS queue {}", sqsProperties.getQueueUrl(), ex);
            return;
        }
        clientWarningLogged = true;
        if (isMissingCredentials(ex)) {
            log.warn("SQS polling is enabled, but AWS credentials are not configured. Set AWS_ACCESS_KEY_ID and "
                    + "AWS_SECRET_ACCESS_KEY, or set AWS_PROFILE to a configured local profile.");
            return;
        }
        log.warn("Unable to receive notification events from SQS queue {}. {}", sqsProperties.getQueueUrl(), ex.getMessage());
    }

    private boolean isMissingCredentials(SdkClientException ex) {
        String message = ex.getMessage();
        return message != null && message.contains("Unable to load credentials");
    }

    private void processMessage(Message message) {
        try {
            log.info("Received SQS notification event. queueUrl={}, messageId={}",
                    sqsProperties.getQueueUrl(), message.messageId());
            notificationOrchestrator.process(message.body());
            deleteMessage(message);
        } catch (NonRetryableNotificationException ex) {
            log.error("Notification event failed with a non-retryable error and will be removed from SQS. messageId={}",
                    message.messageId(), ex);
            deleteMessage(message);
        } catch (RuntimeException ex) {
            log.error("Notification event processing failed and will be retried by SQS. messageId={}",
                    message.messageId(), ex);
        }
    }

    private void deleteMessage(Message message) {
        DeleteMessageRequest request = DeleteMessageRequest.builder()
                .queueUrl(sqsProperties.getQueueUrl())
                .receiptHandle(message.receiptHandle())
                .build();
        sqsClient.deleteMessage(request);
    }
}
