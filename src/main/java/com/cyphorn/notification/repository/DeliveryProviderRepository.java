package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.DeliveryProvider;
import com.cyphorn.notification.enums.ChannelCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryProviderRepository extends JpaRepository<DeliveryProvider, Long> {

    Optional<DeliveryProvider> findFirstByChannelChannelCodeAndActiveTrueOrderByPriorityAsc(ChannelCode channelCode);
}
