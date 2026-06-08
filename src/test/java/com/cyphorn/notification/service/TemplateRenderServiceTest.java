package com.cyphorn.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.cyphorn.notification.config.ThymeleafTemplateConfig;
import com.cyphorn.notification.entity.NotificationTemplateVersion;
import com.cyphorn.notification.enums.ContentType;
import com.cyphorn.notification.model.RenderedNotification;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateRenderServiceTest {

    private final ThymeleafTemplateConfig config = new ThymeleafTemplateConfig();
    private final TemplateRenderService templateRenderService = new TemplateRenderService(
            config.textTemplateEngine(),
            config.htmlTemplateEngine());

    @Test
    void rendersHtmlTemplateWithEscapingAndControlFlow() {
        NotificationTemplateVersion templateVersion = new NotificationTemplateVersion();
        templateVersion.setContentType(ContentType.HTML);
        templateVersion.setSubjectTemplate("Case [[${caseId}]] is [[${status}]]");
        templateVersion.setBodyTemplate("""
                <p>Hello [[${assignedToName}]],</p>
                <p th:if="${urgent}">This case is urgent.</p>
                <ul><li th:each="owner : ${owners}" th:text="${owner}"></li></ul>
                """);

        RenderedNotification rendered = templateRenderService.render(templateVersion, Map.of(
                "caseId", "CASE-1001",
                "status", "OPEN",
                "assignedToName", "<Admin>",
                "urgent", true,
                "owners", List.of("Ops", "Risk")));

        assertThat(rendered.subject()).isEqualTo("Case CASE-1001 is OPEN");
        assertThat(rendered.body()).contains("Hello &lt;Admin&gt;");
        assertThat(rendered.body()).contains("This case is urgent.");
        assertThat(rendered.body()).contains(">Ops<", ">Risk<");
    }

    @Test
    void rendersTextTemplate() {
        NotificationTemplateVersion templateVersion = new NotificationTemplateVersion();
        templateVersion.setContentType(ContentType.TEXT);
        templateVersion.setBodyTemplate("Covenant case [[${caseId}]] assigned to [[${assignedToName}]].");

        RenderedNotification rendered = templateRenderService.render(templateVersion, Map.of(
                "caseId", "CASE-1001",
                "assignedToName", "John"));

        assertThat(rendered.body()).isEqualTo("Covenant case CASE-1001 assigned to John.");
    }
}
