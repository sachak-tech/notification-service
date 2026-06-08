package com.cyphorn.notification.service;

import com.cyphorn.notification.entity.NotificationTemplateVersion;
import com.cyphorn.notification.enums.ContentType;
import com.cyphorn.notification.model.RenderedNotification;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.exceptions.TemplateProcessingException;

@Service
public class TemplateRenderService {

    private final TemplateEngine textTemplateEngine;
    private final TemplateEngine htmlTemplateEngine;

    public TemplateRenderService(@Qualifier("textTemplateEngine") TemplateEngine textTemplateEngine,
                                 @Qualifier("htmlTemplateEngine") TemplateEngine htmlTemplateEngine) {
        this.textTemplateEngine = textTemplateEngine;
        this.htmlTemplateEngine = htmlTemplateEngine;
    }

    public RenderedNotification render(NotificationTemplateVersion templateVersion, Map<String, Object> payload) {
        String subject = renderText(templateVersion.getSubjectTemplate(), payload, textTemplateEngine);
        String body = renderText(templateVersion.getBodyTemplate(), payload, engineFor(templateVersion.getContentType()));
        return new RenderedNotification(subject, body);
    }

    private String renderText(String template, Map<String, Object> payload, TemplateEngine templateEngine) {
        if (template == null) {
            return null;
        }
        Context context = new Context();
        context.setVariables(payload);
        try {
            return templateEngine.process(template, context);
        } catch (TemplateProcessingException ex) {
            throw new IllegalArgumentException("Unable to render notification template", ex);
        }
    }

    private TemplateEngine engineFor(ContentType contentType) {
        return contentType == ContentType.HTML ? htmlTemplateEngine : textTemplateEngine;
    }
}
