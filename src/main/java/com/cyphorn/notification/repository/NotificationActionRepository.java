package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationAction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationActionRepository extends JpaRepository<NotificationAction, Long> {
}
