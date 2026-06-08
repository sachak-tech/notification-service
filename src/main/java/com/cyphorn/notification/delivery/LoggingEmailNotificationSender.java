package com.cyphorn.notification.delivery;

import com.cyphorn.notification.enums.ChannelCode;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.model.RecipientGroup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "notification.delivery.email.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingEmailNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailNotificationSender.class);

    @Override
    public ChannelCode channel() {
        return ChannelCode.EMAIL;
    }

    @Override
    public DeliveryResult send(String subject, String body, RecipientGroup recipients) {
        log.info("Email delivery skipped by configuration. to={}, cc={}, bcc={}, subject={}",
                recipients.getTo(), recipients.getCc(), recipients.getBcc(), subject);
        return DeliveryResult.success("Email logged only");
    }
}
