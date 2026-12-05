package com.transport.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "geoapify")
@Getter
@Setter
public class GeoapifyConfig {
    private String apiKey = "";
    private String baseUrl = "https://api.geoapify.com";
    private String tilesBaseUrl = "https://maps.geoapify.com";
    private int timeoutMs = 8000;
    private int maxRetries = 2;
    private int rateLimitPerSecond = 4;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.startsWith("YOUR_");
    }
}
