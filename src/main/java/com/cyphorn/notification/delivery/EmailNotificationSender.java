package com.cyphorn.notification.delivery;

import com.cyphorn.notification.enums.ChannelCode;
import com.cyphorn.notification.model.DeliveryResult;
import com.cyphorn.notification.model.RecipientGroup;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "notification.delivery.email.enabled", havingValue = "true")
public class EmailNotificationSender implements NotificationSender {

    private final JavaMailSender javaMailSender;
    private final String fromAddress;

    public EmailNotificationSender(JavaMailSender javaMailSender,
                                   @Value("${notification.delivery.email.from:no-reply@example.com}") String fromAddress) {
        this.javaMailSender = javaMailSender;
        this.fromAddress = fromAddress;
    }

    @Override
    public ChannelCode channel() {
        return ChannelCode.EMAIL;
    }

    @Override
    public DeliveryResult send(String subject, String body, RecipientGroup recipients) {
        try {
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true);
            helper.setFrom(fromAddress);
            helper.setTo(toArray(recipients.getTo()));
            if (!recipients.getCc().isEmpty()) {
                helper.setCc(toArray(recipients.getCc()));
            }
            if (!recipients.getBcc().isEmpty()) {
                helper.setBcc(toArray(recipients.getBcc()));
            }
            if (!recipients.getReplyTo().isEmpty()) {
                helper.setReplyTo(recipients.getReplyTo().getFirst());
            }
            helper.setSubject(subject == null ? "" : subject);
            helper.setText(body, true);
            javaMailSender.send(message);
            return DeliveryResult.success("Email sent");
        } catch (MessagingException ex) {
            return DeliveryResult.permanentFailure(ex.getMessage());
        } catch (MailParseException ex) {
            return DeliveryResult.permanentFailure(ex.getMessage());
        } catch (MailException ex) {
            return DeliveryResult.transientFailure(ex.getMessage());
        }
    }

    private String[] toArray(List<String> values) {
        return values.toArray(String[]::new);
    }
}
