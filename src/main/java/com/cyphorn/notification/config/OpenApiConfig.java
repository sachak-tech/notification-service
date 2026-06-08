package com.cyphorn.notification.config;

import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI notificationServiceOpenApi(
            @Value("${spring.application.name:notification-service}") String applicationName) {
        return new OpenAPI()
                .info(new Info()
                        .title("Notification Service API")
                        .description("Enterprise notification service APIs for publishing and dispatching notification events.")
                        .version("v1")
                        .contact(new Contact()
                                .name("Notification Platform Team")
                                .email("notification-platform@example.com"))
                        .license(new License()
                                .name("Internal Use Only")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local development")))
                .tags(List.of(
                        new Tag()
                                .name("Notification Test Publisher")
                                .description("Development-only APIs for publishing events into SQS")))
                .externalDocs(new ExternalDocumentation()
                        .description(applicationName + " service documentation"));
    }

    @Bean
    public GroupedOpenApi notificationApiGroup() {
        return GroupedOpenApi.builder()
                .group("notification-service-v1")
                .packagesToScan("com.cyphorn.notification.controller")
                .pathsToMatch("/api/**")
                .build();
    }
}
