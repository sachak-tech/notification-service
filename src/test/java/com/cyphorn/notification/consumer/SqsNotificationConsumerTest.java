package com.cyphorn.notification.consumer;

import com.cyphorn.notification.config.SqsProperties;
import com.cyphorn.notification.exception.NonRetryableNotificationException;
import com.cyphorn.notification.exception.RetryableNotificationException;
import com.cyphorn.notification.service.NotificationOrchestrator;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

import static org.assertj.core.api.Assertions.assertThat;

class SqsNotificationConsumerTest {

    private static final String QUEUE_URL = "https://sqs.ap-south-1.amazonaws.com/673611059894/notification-queue";

    @Test
    void deletesMessageAfterSuccessfulProcessing() {
        RecordingSqsClient sqs = new RecordingSqsClient(message("message-1", "receipt-1"));
        TestNotificationOrchestrator orchestrator = new TestNotificationOrchestrator(null);
        SqsNotificationConsumer consumer = consumer(sqs.client(), orchestrator);

        consumer.consume();

        assertThat(sqs.deleteCount).isEqualTo(1);
        assertThat(orchestrator.processCount).isEqualTo(1);
    }

    @Test
    void doesNotDeleteMessageAfterRetryableProcessingFailure() {
        RecordingSqsClient sqs = new RecordingSqsClient(message("message-1", "receipt-1"));
        TestNotificationOrchestrator orchestrator = new TestNotificationOrchestrator(
                new RetryableNotificationException("smtp unavailable"));
        SqsNotificationConsumer consumer = consumer(sqs.client(), orchestrator);

        consumer.consume();

        assertThat(sqs.deleteCount).isZero();
        assertThat(orchestrator.processCount).isEqualTo(1);
    }

    @Test
    void deletesMessageAfterNonRetryableProcessingFailure() {
        RecordingSqsClient sqs = new RecordingSqsClient(message("message-1", "receipt-1"));
        TestNotificationOrchestrator orchestrator = new TestNotificationOrchestrator(
                new NonRetryableNotificationException("invalid template"));
        SqsNotificationConsumer consumer = consumer(sqs.client(), orchestrator);

        consumer.consume();

        assertThat(sqs.deleteCount).isEqualTo(1);
        assertThat(orchestrator.processCount).isEqualTo(1);
    }

    private SqsNotificationConsumer consumer(SqsClient sqsClient, NotificationOrchestrator orchestrator) {
        return new SqsNotificationConsumer(sqsClient, sqsProperties(), orchestrator);
    }

    private Message message(String messageId, String receiptHandle) {
        return Message.builder()
                .messageId(messageId)
                .receiptHandle(receiptHandle)
                .body("{}")
                .build();
    }

    private SqsProperties sqsProperties() {
        SqsProperties properties = new SqsProperties();
        properties.setQueueUrl(QUEUE_URL);
        properties.setRegion("ap-south-1");
        return properties;
    }

    private static class TestNotificationOrchestrator extends NotificationOrchestrator {

        private final RuntimeException exception;
        private int processCount;

        TestNotificationOrchestrator(RuntimeException exception) {
            super(null, null, null, null, null, null, null, null);
            this.exception = exception;
        }

        @Override
        public void process(String rawPayload) {
            processCount++;
            if (exception != null) {
                throw exception;
            }
        }
    }

    private static class RecordingSqsClient implements InvocationHandler {

        private final Message message;
        private int deleteCount;

        RecordingSqsClient(Message message) {
            this.message = message;
        }

        SqsClient client() {
            return (SqsClient) Proxy.newProxyInstance(
                    SqsClient.class.getClassLoader(),
                    new Class<?>[] {SqsClient.class},
                    this);
        }

        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            return switch (method.getName()) {
                case "receiveMessage" -> ReceiveMessageResponse.builder()
                        .messages(message)
                        .build();
                case "deleteMessage" -> {
                    DeleteMessageRequest request = (DeleteMessageRequest) args[0];
                    assertThat(request.receiptHandle()).isEqualTo(message.receiptHandle());
                    deleteCount++;
                    yield DeleteMessageResponse.builder().build();
                }
                case "close" -> null;
                case "toString" -> "RecordingSqsClient";
                default -> null;
            };
        }
    }
}
