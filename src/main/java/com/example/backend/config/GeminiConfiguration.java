package com.example.backend.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class GeminiConfiguration {

    private final AppProperties appProperties;

    public GeminiConfiguration(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Bean
    public RestTemplate geminiRestTemplate(RestTemplateBuilder builder) {
        int timeoutMs = appProperties.getGemini().getTimeoutMs();
        return builder
                .setConnectTimeout(Duration.ofMillis(timeoutMs))
                .setReadTimeout(Duration.ofMillis(timeoutMs))
                .build();
    }
}
