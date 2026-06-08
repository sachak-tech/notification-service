package com.cyphorn.notification.repository;

import com.cyphorn.notification.entity.NotificationRule;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRuleRepository extends JpaRepository<NotificationRule, Long> {

    @Query("""
            select r from NotificationRule r
            where r.eventType.eventCode = :eventCode
              and r.active = true
              and r.eventType.active = true
              and (r.effectiveFrom is null or r.effectiveFrom <= :now)
              and (r.effectiveTo is null or r.effectiveTo >= :now)
            order by r.priority asc
            """)
    List<NotificationRule> findActiveRulesForEvent(@Param("eventCode") String eventCode, @Param("now") Instant now);
}
