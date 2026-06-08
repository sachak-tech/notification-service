package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationTemplateVersion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationTemplateVersionRepository extends JpaRepository<NotificationTemplateVersion, Long> {

    List<NotificationTemplateVersion> findByTemplateTemplateCodeAndActiveTrueAndApprovedTrueOrderByVersionNoDesc(
            String templateCode);
}
