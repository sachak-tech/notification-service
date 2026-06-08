package com.cyphorn.notification.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "SQS publish acknowledgement returned by the test publisher endpoint.")
public record PublishNotificationResponse(
        @Schema(description = "SQS queue URL where the event was published.", example = "https://sqs.ap-south-1.amazonaws.com/673611059894/notification-queue")
        String queueUrl,
        @Schema(description = "Notification message key sent as an SQS message attribute.", example = "CASE-1001")
        String key,
        @Schema(description = "SQS message id.", example = "a1b2c3d4-5678-90ab-cdef-111111111111")
        String messageId,
        @Schema(description = "SQS FIFO sequence number. Null for standard queues.", example = "18879009228104745472", nullable = true)
        String sequenceNumber,
        @Schema(description = "Publish status.", example = "PUBLISHED")
        String status
) {
}
