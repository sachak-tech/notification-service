package com.cyphorn.notification.model;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.HashMap;
import java.util.Map;

@Schema(description = "Case notification event published to SQS for notification dispatch.")
public class CaseNotificationEvent {

    @Schema(description = "Unique event id used for idempotency.", example = "evt-1001")
    private String eventId;

    @Schema(description = "System that created the event.", example = "case-service")
    private String sourceSystem;

    @Schema(description = "Business event type used by the notification rule engine.", example = "CASE_STATUS_CHANGED")
    private String eventType;

    @Schema(description = "Correlation id used for tracing the request across services.", example = "corr-1001")
    private String correlationId;

    @Schema(description = "Business case id.", example = "CASE-1001")
    private String caseId;

    @Schema(description = "Case type used by DB configured notification rules.", example = "COVENANT")
    private String caseType;

    @Schema(description = "Case status used by DB configured notification rules.", example = "OPEN")
    private String status;

    @Schema(description = "Name of the user assigned to the case.", example = "John")
    private String assignedToName;

    @Schema(description = "Email address resolved by EVENT_FIELD recipients.", example = "john@example.com")
    private String assignedToEmail;

    @Schema(description = "Phone number resolved by EVENT_FIELD recipients.", example = "+919999999999")
    private String assignedToPhone;

    @Schema(description = "Additional event attributes available to rules and templates.")
    private final Map<String, Object> additionalFields = new HashMap<>();

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public void setSourceSystem(String sourceSystem) {
        this.sourceSystem = sourceSystem;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public String getCaseId() {
        return caseId;
    }

    public void setCaseId(String caseId) {
        this.caseId = caseId;
    }

    public String getCaseType() {
        return caseType;
    }

    public void setCaseType(String caseType) {
        this.caseType = caseType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAssignedToName() {
        return assignedToName;
    }

    public void setAssignedToName(String assignedToName) {
        this.assignedToName = assignedToName;
    }

    public String getAssignedToEmail() {
        return assignedToEmail;
    }

    public void setAssignedToEmail(String assignedToEmail) {
        this.assignedToEmail = assignedToEmail;
    }

    public String getAssignedToPhone() {
        return assignedToPhone;
    }

    public void setAssignedToPhone(String assignedToPhone) {
        this.assignedToPhone = assignedToPhone;
    }

    @JsonAnyGetter
    public Map<String, Object> getAdditionalFields() {
        return additionalFields;
    }

    @JsonAnySetter
    public void addAdditionalField(String name, Object value) {
        additionalFields.put(name, value);
    }
}
