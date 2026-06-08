package com.cyphorn.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.StringTemplateResolver;

@Configuration
public class ThymeleafTemplateConfig {

    @Bean
    public TemplateEngine textTemplateEngine() {
        return templateEngine(TemplateMode.TEXT);
    }

    @Bean
    public TemplateEngine htmlTemplateEngine() {
        return templateEngine(TemplateMode.HTML);
    }

    private TemplateEngine templateEngine(TemplateMode templateMode) {
        StringTemplateResolver resolver = new StringTemplateResolver();
        resolver.setTemplateMode(templateMode);
        resolver.setCacheable(false);

        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        return templateEngine;
    }
}
