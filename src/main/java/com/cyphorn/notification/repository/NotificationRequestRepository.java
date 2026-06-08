package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationRequest;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRequestRepository extends JpaRepository<NotificationRequest, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<NotificationRequest> findByIdempotencyKey(String idempotencyKey);
}
