package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.entity.User;
import com.transport.enums.UserRole;
import com.transport.exception.UnauthorizedException;
import com.transport.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class JwtService {

    private final AppProperties appProperties;
    private final Environment environment;
    private final SecureRandom secureRandom = new SecureRandom();
    private SecretKey signingKey;

    @PostConstruct
    void init() {
        String secret = appProperties.getJwt().getSecret();
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        boolean isWeakProdSecret = isProd && (secret == null
                || secret.startsWith("change-me")
                || secret.startsWith("dev-docker-secret")
                || secret.startsWith("YOUR_"));
        if (secret == null || secret.length() < 32 || isWeakProdSecret) {
            throw new IllegalStateException(
                    "JWT_SECRET must be configured with at least 32 characters (64+ recommended in production).");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 64) {
            keyBytes = sha256Bytes(keyBytes);
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(appProperties.getJwt().getAccessExpirationMs());
        var builder = Jwts.builder()
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry));
        if (user.getMobileNumber() != null) {
            builder.claim("mobile", user.getMobileNumber());
        }
        if (user.getEmail() != null) {
            builder.claim("email", user.getEmail());
        }
        return builder.signWith(signingKey).compact();
    }

    public UserPrincipal parseAccessToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            UUID userId = UUID.fromString(claims.getSubject());
            UserRole role = UserRole.valueOf(claims.get("role", String.class));
            String mobile = claims.get("mobile", String.class);
            return new UserPrincipal(userId, mobile, role);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid or expired access token", "INVALID_TOKEN");
        }
    }

    public String generateRefreshToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashToken(String rawToken) {
        return HexFormat.of().formatHex(sha256Bytes(rawToken.getBytes(StandardCharsets.UTF_8)));
    }

    private byte[] sha256Bytes(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
