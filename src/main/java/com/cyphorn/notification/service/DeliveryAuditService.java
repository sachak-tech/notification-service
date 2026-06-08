package com.cyphorn.notification.service;

import com.cyphorn.notification.entity.NotificationDelivery;
import com.cyphorn.notification.entity.NotificationDeliveryAttempt;
import com.cyphorn.notification.enums.DeliveryStatus;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.repository.NotificationDeliveryAttemptRepository;
import com.cyphorn.notification.repository.NotificationDeliveryRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class DeliveryAuditService {

    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDeliveryAttemptRepository attemptRepository;

    public DeliveryAuditService(NotificationDeliveryRepository deliveryRepository,
                                NotificationDeliveryAttemptRepository attemptRepository) {
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
    }

    public NotificationDelivery savePending(NotificationDelivery delivery) {
        return deliveryRepository.save(delivery);
    }

    public void recordAttempt(NotificationDelivery delivery, DeliveryResult result, String providerCode) {
        delivery.setStatus(result.success() ? DeliveryStatus.SENT : DeliveryStatus.FAILED);
        delivery.setProviderCode(providerCode);
        if (result.success()) {
            delivery.setSentAt(Instant.now());
        } else {
            delivery.setErrorMessage(result.errorMessage());
        }
        deliveryRepository.save(delivery);

        NotificationDeliveryAttempt attempt = new NotificationDeliveryAttempt();
        attempt.setDelivery(delivery);
        attempt.setAttemptNo(1);
        attempt.setProviderCode(providerCode);
        attempt.setStatus(delivery.getStatus());
        attempt.setResponsePayload(result.providerResponse());
        attempt.setErrorMessage(result.errorMessage());
        attemptRepository.save(attempt);
    }
}
