package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.ChangePasswordRequest;
import com.transport.dto.request.LoginRequest;
import com.transport.dto.request.RegisterRequest;
import com.transport.dto.request.UpdateProfileRequest;
import com.transport.dto.response.AuthResponse;
import com.transport.dto.response.UserResponse;
import com.transport.entity.RefreshSession;
import com.transport.entity.User;
import com.transport.enums.VerificationStatus;
import com.transport.exception.BadRequestException;
import com.transport.exception.ConflictException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.exception.UnauthorizedException;
import com.transport.repository.RefreshSessionRepository;
import com.transport.repository.UserRepository;
import com.transport.validation.IndianMobileValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties appProperties;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Passwords do not match", "PASSWORD_MISMATCH");
        }
        String normalizedMobile = IndianMobileValidator.normalizeAndValidate(request.getMobileNumber());
        if (userRepository.existsByMobileNumberAndRole(normalizedMobile, request.getRole())) {
            throw new ConflictException(
                    "An account with this mobile number already exists for role " + request.getRole(),
                    "DUPLICATE_ACCOUNT");
        }

        User user = User.builder()
                .fullName(request.getFullName().trim())
                .mobileNumber(normalizedMobile)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .mobileVerified(false)
                .verificationStatus(VerificationStatus.UNVERIFIED)
                .build();
        user = userRepository.save(user);

        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedMobile = IndianMobileValidator.normalizeAndValidate(request.getMobileNumber());
        User user = userRepository.findByMobileNumberAndRole(normalizedMobile, request.getRole())
                .orElseThrow(() -> new UnauthorizedException("Invalid mobile number or password", "INVALID_CREDENTIALS"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid mobile number or password", "INVALID_CREDENTIALS");
        }

        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is required", "INVALID_REFRESH_TOKEN");
        }
        String hash = jwtService.hashToken(rawRefreshToken);
        RefreshSession session = refreshSessionRepository.findByRefreshTokenHashWithUser(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh session", "INVALID_REFRESH_TOKEN"));

        Instant now = Instant.now();
        if (session.getRevokedAt() != null) {
            // Replay detected: revoke all active sessions for this user
            refreshSessionRepository.revokeAllActiveByUserId(session.getUser().getId(), now);
            throw new UnauthorizedException("Refresh token was already used or revoked", "REFRESH_TOKEN_REUSED");
        }
        if (session.getExpiresAt().isBefore(now)) {
            session.setRevokedAt(now);
            refreshSessionRepository.save(session);
            throw new UnauthorizedException("Refresh session has expired. Please login again.", "REFRESH_TOKEN_EXPIRED");
        }

        session.setRevokedAt(now);
        refreshSessionRepository.save(session);
        return issueTokens(session.getUser());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = jwtService.hashToken(rawRefreshToken);
        refreshSessionRepository.findByRefreshTokenHashWithUser(hash).ifPresent(session -> {
            if (session.getRevokedAt() == null) {
                session.setRevokedAt(Instant.now());
                refreshSessionRepository.save(session);
            }
        });
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found", "USER_NOT_FOUND"));
        return toUserResponse(user);
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found", "USER_NOT_FOUND"));
        user.setFullName(request.getFullName().trim());
        user = userRepository.save(user);
        return toUserResponse(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New passwords do not match", "PASSWORD_MISMATCH");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found", "USER_NOT_FOUND"));
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect", "INVALID_CURRENT_PASSWORD");
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshSessionRepository.revokeAllActiveByUserId(userId, Instant.now());
    }

    public boolean isOtpEnabled() {
        return appProperties.getOtp().isEnabled();
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = jwtService.generateRefreshToken();
        String refreshHash = jwtService.hashToken(rawRefreshToken);

        RefreshSession session = RefreshSession.builder()
                .user(user)
                .refreshTokenHash(refreshHash)
                .expiresAt(Instant.now().plusMillis(appProperties.getJwt().getRefreshExpirationMs()))
                .build();
        refreshSessionRepository.save(session);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresInMs(appProperties.getJwt().getAccessExpirationMs())
                .user(toUserResponse(user))
                .build();
    }

    public static UserResponse toUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .mobileNumber(user.getMobileNumber())
                .role(user.getRole())
                .mobileVerified(user.isMobileVerified())
                .verificationStatus(user.getVerificationStatus())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
