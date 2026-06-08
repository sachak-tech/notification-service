package com.cyphorn.notification.service;

import com.cyphorn.notification.delivery.NotificationSender;
import com.cyphorn.notification.delivery.NotificationSenderRegistry;
import com.cyphorn.notification.entity.NotificationAction;
import com.cyphorn.notification.entity.NotificationDelivery;
import com.cyphorn.notification.entity.NotificationRequest;
import com.cyphorn.notification.entity.NotificationRule;
import com.cyphorn.notification.enums.ChannelCode;
import com.cyphorn.notification.enums.DeliveryStatus;
import com.cyphorn.notification.enums.RequestStatus;
import com.cyphorn.notification.exception.NonRetryableNotificationException;
import com.cyphorn.notification.exception.RetryableNotificationException;
import com.cyphorn.notification.model.CaseNotificationEvent;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.model.RecipientGroup;
import com.cyphorn.notification.model.RenderedNotification;
import com.cyphorn.notification.repository.NotificationDeliveryRepository;
import com.cyphorn.notification.repository.NotificationRequestRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationOrchestrator {

    private static final String DEFAULT_CASE_EVENT_TYPE = "CASE_STATUS_CHANGED";

    private final EventPayloadService eventPayloadService;
    private final NotificationRequestRepository requestRepository;
    private final NotificationRuleEngine ruleEngine;
    private final RecipientResolver recipientResolver;
    private final TemplateRenderService templateRenderService;
    private final NotificationSenderRegistry senderRegistry;
    private final NotificationDeliveryRepository deliveryRepository;
    private final DeliveryAuditService deliveryAuditService;

    public NotificationOrchestrator(EventPayloadService eventPayloadService,
                                    NotificationRequestRepository requestRepository,
                                    NotificationRuleEngine ruleEngine,
                                    RecipientResolver recipientResolver,
                                    TemplateRenderService templateRenderService,
                                    NotificationSenderRegistry senderRegistry,
                                    NotificationDeliveryRepository deliveryRepository,
                                    DeliveryAuditService deliveryAuditService) {
        this.eventPayloadService = eventPayloadService;
        this.requestRepository = requestRepository;
        this.ruleEngine = ruleEngine;
        this.recipientResolver = recipientResolver;
        this.templateRenderService = templateRenderService;
        this.senderRegistry = senderRegistry;
        this.deliveryRepository = deliveryRepository;
        this.deliveryAuditService = deliveryAuditService;
    }

    @Transactional(noRollbackFor = NonRetryableNotificationException.class)
    public void process(String rawPayload) {

        CaseNotificationEvent event;
        try {
            event = eventPayloadService.parse(rawPayload);
        } catch (IllegalArgumentException ex) {
            throw new NonRetryableNotificationException("Invalid notification event payload", ex);
        }
        String eventType = hasText(event.getEventType()) ? event.getEventType() : DEFAULT_CASE_EVENT_TYPE;
        event.setEventType(eventType);

        String idempotencyKey = eventPayloadService.idempotencyKey(event);
        if (requestRepository.existsByIdempotencyKey(idempotencyKey)) {
            return;
        }

        NotificationRequest request = new NotificationRequest();
        request.setEventId(event.getEventId());
        request.setSourceSystem(event.getSourceSystem());
        request.setEventType(eventType);
        request.setCorrelationId(event.getCorrelationId());
        request.setIdempotencyKey(idempotencyKey);
        request.setPayloadJson(eventPayloadService.toJson(event));
        request = requestRepository.save(request);

        try {
            Map<String, Object> payload = eventPayloadService.toMap(event);
            List<NotificationRule> rules = ruleEngine.findMatchingRules(eventType, payload);
            for (NotificationRule rule : rules) {
                processRule(request, rule, payload);
            }
            request.setStatus(RequestStatus.PROCESSED);
        } catch (RuntimeException ex) {
            request.setStatus(RequestStatus.FAILED);
            throw ex;
        } finally {
            requestRepository.save(request);
        }
    }

    private void processRule(NotificationRequest request, NotificationRule rule, Map<String, Object> payload) {
        rule.getActions()
                .stream()
                .filter(NotificationAction::isActive)
                .sorted(Comparator.comparingInt(NotificationAction::getPriority))
                .forEach(action -> processAction(request, action, payload));
    }

    private void processAction(NotificationRequest request, NotificationAction action, Map<String, Object> payload) {
        ChannelCode channelCode = action.getChannel().getChannelCode();
        RecipientGroup recipients = recipientResolver.resolve(action.getRecipients(), payload);
        RenderedNotification renderedNotification;
        try {
            renderedNotification = templateRenderService.render(action.getTemplateVersion(), payload);
        } catch (IllegalArgumentException ex) {
            throw new NonRetryableNotificationException("Unable to render notification template for action "
                    + action.getActionCode(), ex);
        }

        NotificationDelivery delivery = new NotificationDelivery();
        delivery.setRequest(request);
        delivery.setAction(action);
        delivery.setChannelCode(channelCode.name());
        delivery.setProviderCode(action.getProvider() == null ? null : action.getProvider().getProviderCode());
        delivery.setRecipientTo(String.join(",", recipients.getTo()));
        delivery.setRecipientCc(String.join(",", recipients.getCc()));
        delivery.setRecipientBcc(String.join(",", recipients.getBcc()));
        delivery.setSubject(renderedNotification.subject());
        delivery.setBody(renderedNotification.body());

        if (recipients.getTo().isEmpty()) {
            delivery.setStatus(DeliveryStatus.SKIPPED);
            delivery.setErrorMessage("No TO recipient resolved");
            deliveryRepository.save(delivery);
            if (action.isMandatory()) {
                throw new NonRetryableNotificationException("Mandatory notification action "
                        + action.getActionCode() + " has no TO recipient");
            }
            return;
        }

        delivery = deliveryAuditService.savePending(delivery);
        NotificationSender sender;
        try {
            sender = senderRegistry.get(channelCode);
        } catch (UnsupportedOperationException ex) {
            DeliveryResult result = DeliveryResult.permanentFailure("No sender registered for channel: " + channelCode);
            deliveryAuditService.recordAttempt(delivery, result, delivery.getProviderCode());
            if (action.isMandatory()) {
                throw new NonRetryableNotificationException("No sender registered for mandatory channel " + channelCode, ex);
            }
            return;
        }
        DeliveryResult result = sender.send(renderedNotification.subject(), renderedNotification.body(), recipients);
        deliveryAuditService.recordAttempt(delivery, result, delivery.getProviderCode());
        if (!result.success() && action.isMandatory()) {
            if (result.retryableFailure()) {
                throw new RetryableNotificationException("Mandatory notification action "
                        + action.getActionCode() + " failed with retryable delivery error: "
                        + result.errorMessage());
            }
            throw new NonRetryableNotificationException("Mandatory notification action "
                    + action.getActionCode() + " failed with non-retryable delivery error: "
                    + result.errorMessage());
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
