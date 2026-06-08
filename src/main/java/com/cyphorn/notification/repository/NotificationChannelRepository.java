package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationChannel;
import com.cyphorn.notification.enums.ChannelCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationChannelRepository extends JpaRepository<NotificationChannel, Long> {

    Optional<NotificationChannel> findByChannelCodeAndActiveTrue(ChannelCode channelCode);
}
