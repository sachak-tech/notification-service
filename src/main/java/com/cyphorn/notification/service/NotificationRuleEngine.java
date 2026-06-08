package com.cyphorn.notification.service;

import com.cyphorn.notification.entity.NotificationRule;
import com.cyphorn.notification.entity.NotificationRuleCondition;
import com.cyphorn.notification.enums.ConditionOperator;
import com.cyphorn.notification.repository.NotificationRuleRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class NotificationRuleEngine {

    private final NotificationRuleRepository ruleRepository;

    public NotificationRuleEngine(NotificationRuleRepository ruleRepository) {
        this.ruleRepository = ruleRepository;
    }

    public List<NotificationRule> findMatchingRules(String eventType, Map<String, Object> payload) {
        return ruleRepository.findActiveRulesForEvent(eventType, Instant.now())
                .stream()
                .filter(rule -> matchesAllConditions(rule, payload))
                .toList();
    }

    private boolean matchesAllConditions(NotificationRule rule, Map<String, Object> payload) {
        return rule.getConditions()
                .stream()
                .anyMatch(condition -> matches(condition, payload));
    }

    private boolean matches(NotificationRuleCondition condition, Map<String, Object> payload) {
        Object actualValue = payload.get(condition.getFieldName());
        ConditionOperator operator = condition.getOperator();

        if (operator == ConditionOperator.EXISTS) {
            return actualValue != null;
        }
        if (operator == ConditionOperator.NOT_EXISTS) {
            return actualValue == null;
        }

        String actual = normalize(actualValue);
        String expected = normalize(condition.getFieldValue());

        return switch (operator) {
            case EQUALS -> Objects.equals(actual, expected);
            case NOT_EQUALS -> !Objects.equals(actual, expected);
            case IN -> splitValues(expected).contains(actual);
            case NOT_IN -> !splitValues(expected).contains(actual);
            case EXISTS, NOT_EXISTS -> false;
        };
    }

    private List<String> splitValues(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(this::normalize)
                .toList();
    }

    private String normalize(Object value) {
        return value == null ? null : value.toString().trim().toUpperCase();
    }
}
