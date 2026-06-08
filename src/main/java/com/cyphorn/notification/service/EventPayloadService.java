package com.cyphorn.notification.service;

import com.cyphorn.notification.model.CaseNotificationEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class EventPayloadService {

    private final ObjectMapper objectMapper;

    public EventPayloadService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public CaseNotificationEvent parse(String payload) {
        try {
            return objectMapper.readValue(payload, CaseNotificationEvent.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid notification event payload", ex);
        }
    }

    public String toJson(CaseNotificationEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Unable to serialize notification event payload", ex);
        }
    }

    public Map<String, Object> toMap(CaseNotificationEvent event) {
        Map<String, Object> values = objectMapper.convertValue(event, LinkedHashMap.class);
        values.putAll(event.getAdditionalFields());
        return values;
    }

    public String idempotencyKey(CaseNotificationEvent event) {
        if (hasText(event.getEventId())) {
            return event.getEventId();
        }
        return String.join(":",
                nullToBlank(event.getSourceSystem()),
                nullToBlank(event.getEventType()),
                nullToBlank(event.getCaseId()),
                nullToBlank(event.getCaseType()),
                nullToBlank(event.getStatus()));
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String nullToBlank(String value) {
        return value == null ? "" : value;
    }
}
