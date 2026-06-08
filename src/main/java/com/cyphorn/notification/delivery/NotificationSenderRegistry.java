package com.cyphorn.notification.delivery;

import com.cyphorn.notification.enums.ChannelCode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class NotificationSenderRegistry {

    private final Map<ChannelCode, NotificationSender> senders = new EnumMap<>(ChannelCode.class);

    public NotificationSenderRegistry(List<NotificationSender> senderList) {
        senderList.forEach(sender -> senders.put(sender.channel(), sender));
    }

    public NotificationSender get(ChannelCode channelCode) {
        NotificationSender sender = senders.get(channelCode);
        if (sender == null) {
            throw new UnsupportedOperationException("No sender registered for channel: " + channelCode);
        }
        return sender;
    }
}
