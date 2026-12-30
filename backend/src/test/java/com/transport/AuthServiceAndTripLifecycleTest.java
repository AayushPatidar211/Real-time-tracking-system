package com.transport;

import com.transport.config.AppProperties;
import com.transport.dto.request.ChangePasswordRequest;
import com.transport.dto.request.LoginRequest;
import com.transport.dto.request.RegisterRequest;
import com.transport.entity.RefreshSession;
import com.transport.entity.User;
import com.transport.enums.UserRole;
import com.transport.enums.VerificationStatus;
import com.transport.exception.ConflictException;
import com.transport.exception.UnauthorizedException;
import com.transport.repository.RefreshSessionRepository;
import com.transport.repository.UserRepository;
import com.transport.service.AuthService;
import com.transport.service.GoogleTokenVerifier;
import com.transport.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceAndTripLifecycleTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshSessionRepository refreshSessionRepository;
    @Mock private GoogleTokenVerifier googleTokenVerifier;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() throws Exception {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("test-jwt-secret-key-at-least-64-characters-long-for-unit-testing");
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(props, new MockEnvironment());
        var initMethod = JwtService.class.getDeclaredMethod("init");
        initMethod.setAccessible(true);
        initMethod.invoke(jwtService);

        authService = new AuthService(userRepository, refreshSessionRepository, passwordEncoder, jwtService, props, googleTokenVerifier);
    }

    @Test
    void shouldRegisterUserWithUnverifiedStatusWhenOtpDisabledAndRejectDuplicates() {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Ananya Verma");
        req.setMobileNumber("9876543210");
        req.setPassword("Secret@123");
        req.setConfirmPassword("Secret@123");
        req.setRole(UserRole.PASSENGER);

        when(userRepository.existsByMobileNumberAndRole("+919876543210", UserRole.PASSENGER)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        var auth = authService.register(req);
        assertThat(auth.getUser().isMobileVerified()).isFalse();
        assertThat(auth.getUser().getVerificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
        assertThat(auth.getAccessToken()).isNotBlank();
        assertThat(auth.getRefreshToken()).isNotBlank();

        when(userRepository.existsByMobileNumberAndRole("+919876543210", UserRole.PASSENGER)).thenReturn(true);
        assertThatThrownBy(() -> authService.register(req)).isInstanceOf(ConflictException.class);
    }

    @Test
    void shouldRotateRefreshTokenAndRevokeAllSessionsOnReuse() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .fullName("Rajesh Driver")
                .mobileNumber("+919876543210")
                .passwordHash(passwordEncoder.encode("Secret@123"))
                .role(UserRole.DRIVER)
                .build();

        String rawToken = "sample-raw-refresh-token";
        String hash = jwtService.hashToken(rawToken);
        RefreshSession activeSession = RefreshSession.builder()
                .id(UUID.randomUUID())
                .user(user)
                .refreshTokenHash(hash)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(refreshSessionRepository.findByRefreshTokenHashWithUser(hash)).thenReturn(Optional.of(activeSession));
        var rotated = authService.refresh(rawToken);
        assertThat(rotated.getAccessToken()).isNotBlank();
        assertThat(activeSession.getRevokedAt()).isNotNull();

        // Replay of already-revoked token must trigger full session revocation
        assertThatThrownBy(() -> authService.refresh(rawToken)).isInstanceOf(UnauthorizedException.class);
        verify(refreshSessionRepository).revokeAllActiveByUserId(eq(user.getId()), any());
    }

    @Test
    void shouldRejectInvalidLoginAndRevokeSessionsOnPasswordChange() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .mobileNumber("+919876543210")
                .passwordHash(passwordEncoder.encode("Secret@123"))
                .role(UserRole.DRIVER)
                .build();

        when(userRepository.findByMobileNumberAndRole("+919876543210", UserRole.DRIVER)).thenReturn(Optional.of(user));
        LoginRequest bad = new LoginRequest();
        bad.setMobileNumber("9876543210");
        bad.setPassword("WrongPass");
        bad.setRole(UserRole.DRIVER);
        assertThatThrownBy(() -> authService.login(bad)).isInstanceOf(UnauthorizedException.class);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        ChangePasswordRequest cp = new ChangePasswordRequest();
        cp.setCurrentPassword("Secret@123");
        cp.setNewPassword("NewSecret@123");
        cp.setConfirmPassword("NewSecret@123");
        authService.changePassword(user.getId(), cp);

        verify(refreshSessionRepository).revokeAllActiveByUserId(eq(user.getId()), any());
    }
}
