package com.cyphorn.notification.service;

import com.cyphorn.notification.entity.NotificationRecipient;
import com.cyphorn.notification.enums.RecipientRole;
import com.cyphorn.notification.enums.RecipientType;
import com.cyphorn.notification.model.RecipientGroup;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class RecipientResolver {

    public RecipientGroup resolve(List<NotificationRecipient> recipients, Map<String, Object> payload) {
        RecipientGroup group = new RecipientGroup();
        recipients.stream()
                .filter(NotificationRecipient::isActive)
                .forEach(recipient -> addRecipient(group, recipient.getRecipientRole(), resolveValue(recipient, payload)));
        return group;
    }

    private String resolveValue(NotificationRecipient recipient, Map<String, Object> payload) {
        RecipientType type = recipient.getRecipientType();
        if (type == RecipientType.EVENT_FIELD) {
            Object value = payload.get(recipient.getRecipientValue());
            return value == null ? null : value.toString();
        }
        if (type == RecipientType.STATIC_EMAIL || type == RecipientType.STATIC_PHONE || type == RecipientType.DL) {
            return recipient.getRecipientValue();
        }
        throw new UnsupportedOperationException("Recipient type is not implemented yet: " + type);
    }

    private void addRecipient(RecipientGroup group, RecipientRole role, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        switch (role) {
            case TO -> group.getTo().add(value);
            case CC -> group.getCc().add(value);
            case BCC -> group.getBcc().add(value);
            case REPLY_TO -> group.getReplyTo().add(value);
        }
    }
}
