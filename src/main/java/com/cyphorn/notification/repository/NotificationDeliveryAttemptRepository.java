package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationDeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryAttemptRepository extends JpaRepository<NotificationDeliveryAttempt, Long> {
}
