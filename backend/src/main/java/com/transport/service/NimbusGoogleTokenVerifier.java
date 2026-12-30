package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.exception.ExternalServiceException;
import com.transport.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class NimbusGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Set<String> VALID_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );

    private final AppProperties appProperties;
    private volatile JwtDecoder cachedDecoder;
    private volatile String configuredJwkSetUri;
    private volatile String configuredClientId;

    @Override
    public GoogleUserInfo verify(String idToken) {
        AppProperties.GoogleOAuth cfg = appProperties.getGoogleOauth();
        if (!cfg.isConfigured()) {
            throw new ExternalServiceException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GOOGLE_OAUTH_NOT_CONFIGURED",
                    "Google OAuth 2.0 is not configured on the backend (GOOGLE_CLIENT_ID is missing).");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new UnauthorizedException("Google ID token is required", "INVALID_GOOGLE_TOKEN");
        }

        try {
            Jwt jwt = getOrCreateDecoder(cfg).decode(idToken);
            String sub = jwt.getSubject();
            String email = jwt.getClaimAsString("email");
            Boolean emailVerified = jwt.getClaimAsBoolean("email_verified");

            if (sub == null || sub.isBlank() || email == null || email.isBlank() || !Boolean.TRUE.equals(emailVerified)) {
                throw new UnauthorizedException("Invalid or unverified Google account", "INVALID_GOOGLE_TOKEN");
            }

            String fullName = jwt.getClaimAsString("name");
            String pictureUrl = jwt.getClaimAsString("picture");
            return new GoogleUserInfo(sub, email, true, fullName, pictureUrl);
        } catch (UnauthorizedException ex) {
            throw ex;
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Google ID token verification failed: {}", ex.getMessage());
            throw new UnauthorizedException("Invalid or expired Google ID token", "INVALID_GOOGLE_TOKEN");
        }
    }

    private JwtDecoder getOrCreateDecoder(AppProperties.GoogleOAuth cfg) {
        String jwkUri = cfg.getJwkSetUri();
        String clientId = cfg.getClientId();
        if (cachedDecoder != null
                && jwkUri.equals(configuredJwkSetUri)
                && clientId.equals(configuredClientId)) {
            return cachedDecoder;
        }
        synchronized (this) {
            if (cachedDecoder == null
                    || !jwkUri.equals(configuredJwkSetUri)
                    || !clientId.equals(configuredClientId)) {
                NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkUri).build();
                OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                        new JwtTimestampValidator(),
                        jwt -> {
                            String iss = jwt.getIssuer() != null ? jwt.getIssuer().toString() : jwt.getClaimAsString("iss");
                            if (iss == null || !VALID_ISSUERS.contains(iss)) {
                                return OAuth2TokenValidatorResult.failure(
                                        new OAuth2Error("invalid_token", "Invalid Google token issuer", null));
                            }
                            List<String> aud = jwt.getAudience();
                            if (aud == null || !aud.contains(clientId)) {
                                return OAuth2TokenValidatorResult.failure(
                                        new OAuth2Error("invalid_token", "Google token audience mismatch", null));
                            }
                            return OAuth2TokenValidatorResult.success();
                        }
                );
                decoder.setJwtValidator(validator);
                this.cachedDecoder = decoder;
                this.configuredJwkSetUri = jwkUri;
                this.configuredClientId = clientId;
            }
            return cachedDecoder;
        }
    }
}
