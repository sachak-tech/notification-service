package com.cyphorn.notification.controller;

import com.cyphorn.notification.model.CaseNotificationEvent;
import com.cyphorn.notification.model.PublishNotificationResponse;
import com.cyphorn.notification.publisher.NotificationEventPublisher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test/notifications")
@ConditionalOnProperty(name = "notification.sqs.enabled", havingValue = "true", matchIfMissing = true)
@Tag(name = "Notification Test Publisher")
public class NotificationTestController {

    private final NotificationEventPublisher publisher;

    public NotificationTestController(NotificationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @PostMapping("/publish")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Publish a notification event to SQS",
            description = "Development/test endpoint that publishes a case notification event to the configured SQS queue."
    )
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            description = "Case notification event payload.",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = CaseNotificationEvent.class),
                    examples = @ExampleObject(
                            name = "Covenant Open Case",
                            value = """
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
                                    """
                    )
            )
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "202",
                    description = "Event published successfully.",
                    content = @Content(schema = @Schema(implementation = PublishNotificationResponse.class))),
            @ApiResponse(responseCode = "500", description = "SQS publish failed.", content = @Content)
    })
    public PublishNotificationResponse publish(@RequestBody CaseNotificationEvent event) {
        return publisher.publish(event);
    }
}
