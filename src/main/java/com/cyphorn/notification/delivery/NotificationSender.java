package com.cyphorn.notification.delivery;

import com.cyphorn.notification.enums.ChannelCode;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.model.RecipientGroup;

public interface NotificationSender {

    ChannelCode channel();

    DeliveryResult send(String subject, String body, RecipientGroup recipients);
}
