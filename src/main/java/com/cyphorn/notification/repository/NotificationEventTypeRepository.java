package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationEventType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationEventTypeRepository extends JpaRepository<NotificationEventType, Long> {

    Optional<NotificationEventType> findByEventCodeAndActiveTrue(String eventCode);
}
