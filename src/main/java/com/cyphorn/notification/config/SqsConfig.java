package com.cyphorn.notification.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(SqsProperties.class)
@ConditionalOnProperty(name = "notification.sqs.enabled", havingValue = "true", matchIfMissing = true)
public class SqsConfig {

    @Bean
    public SqsClient sqsClient(SqsProperties sqsProperties) {
        return SqsClient.builder()
                .region(Region.of(sqsProperties.getRegion()))
                .credentialsProvider(credentialsProvider(sqsProperties))
                .build();
    }

    private AwsCredentialsProvider credentialsProvider(SqsProperties sqsProperties) {
        if (hasText(sqsProperties.getAccessKey()) && hasText(sqsProperties.getSecretKey())) {
            if (hasText(sqsProperties.getSessionToken())) {
                return StaticCredentialsProvider.create(AwsSessionCredentials.create(
                        sqsProperties.getAccessKey(),
                        sqsProperties.getSecretKey(),
                        sqsProperties.getSessionToken()));
            }
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(
                    sqsProperties.getAccessKey(),
                    sqsProperties.getSecretKey()));
        }
        if (hasText(sqsProperties.getProfileName())) {
            return ProfileCredentialsProvider.create(sqsProperties.getProfileName());
        }
        return DefaultCredentialsProvider.create();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
