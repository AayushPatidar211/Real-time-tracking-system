package com.transport.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "app")
@Getter
@Setter
public class AppProperties {

    private String frontendUrl = "http://localhost:5173";
    private List<String> corsAllowedOrigins = List.of("http://localhost:5173");
    private Jwt jwt = new Jwt();
    private Otp otp = new Otp();
    private Tracking tracking = new Tracking();
    private Eta eta = new Eta();
    private Swagger swagger = new Swagger();
    private GoogleOAuth googleOauth = new GoogleOAuth();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long accessExpirationMs = 900_000L;
        private long refreshExpirationMs = 604_800_000L;
    }

    @Getter
    @Setter
    public static class Otp {
        private boolean enabled = false;
        private int expirationSeconds = 300;
        private int resendCooldownSeconds = 60;
        private int maxAttempts = 5;
    }

    @Getter
    @Setter
    public static class Tracking {
        private long gpsUpdateIntervalMs = 5000L;
        private long delayedThresholdMs = 30_000L;
        private long unavailableThresholdMs = 120_000L;
        private long staleTripExpiryMs = 1_800_000L;
        private int historyRetentionDays = 7;
        private double maxAccuracyMeters = 150.0;
        private double maxSpeedMps = 42.0;
        private double maxJumpMeters = 1500.0;
        private long maxClockSkewMs = 120_000L;
        private double maxRouteDeviationMeters = 500.0;
        private double pickupMatchRadiusMeters = 2500.0;
        private double destinationMatchRadiusMeters = 2500.0;
    }

    @Getter
    @Setter
    public static class Eta {
        private long refreshIntervalMs = 60_000L;
        private double defaultFallbackSpeedMps = 9.72;
    }

    @Getter
    @Setter
    public static class Swagger {
        private boolean enabled = true;
    }

    @Getter
    @Setter
    public static class GoogleOAuth {
        private String clientId = "";
        private String jwkSetUri = "https://www.googleapis.com/oauth2/v3/certs";

        public boolean isConfigured() {
            return clientId != null && !clientId.isBlank() && !clientId.startsWith("YOUR_");
        }
    }
}
