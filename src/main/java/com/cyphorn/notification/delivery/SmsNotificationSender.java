package com.cyphorn.notification.delivery;

import com.cyphorn.notification.enums.ChannelCode;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.model.RecipientGroup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SmsNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(SmsNotificationSender.class);

    @Override
    public ChannelCode channel() {
        return ChannelCode.SMS;
    }

    @Override
    public DeliveryResult send(String subject, String body, RecipientGroup recipients) {
        log.info("SMS provider placeholder invoked. to={}", recipients.getTo());
        return DeliveryResult.success("SMS logged only");
    }
}
