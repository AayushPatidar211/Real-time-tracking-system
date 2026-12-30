package com.transport;

import com.transport.config.AppProperties;
import com.transport.config.CorsConfig;
import com.transport.config.SecurityConfig;
import com.transport.controller.AuthController;
import com.transport.controller.BusController;
import com.transport.controller.PassengerController;
import com.transport.dto.request.ChangePasswordRequest;
import com.transport.dto.request.GoogleAuthRequest;
import com.transport.dto.request.LoginRequest;
import com.transport.dto.request.UpdateProfileRequest;
import com.transport.dto.response.AuthResponse;
import com.transport.entity.RefreshSession;
import com.transport.entity.User;
import com.transport.enums.AuthProvider;
import com.transport.enums.UserRole;
import com.transport.enums.VerificationStatus;
import com.transport.exception.BadRequestException;
import com.transport.exception.ExternalServiceException;
import com.transport.exception.UnauthorizedException;
import com.transport.repository.RefreshSessionRepository;
import com.transport.repository.TripRepository;
import com.transport.repository.UserRepository;
import com.transport.security.JwtAuthenticationFilter;
import com.transport.security.RateLimitFilter;
import com.transport.security.RestAccessDeniedHandler;
import com.transport.security.RestAuthenticationEntryPoint;
import com.transport.security.UserPrincipal;
import com.transport.service.*;
import com.transport.websocket.StompAuthChannelInterceptor;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GoogleOAuthTest {

    private static JwtService createJwtService() throws Exception {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("test-jwt-secret-key-at-least-64-characters-long-for-unit-testing");
        JwtService jwtService = new JwtService(props, new MockEnvironment());
        var initMethod = JwtService.class.getDeclaredMethod("init");
        initMethod.setAccessible(true);
        initMethod.invoke(jwtService);
        return jwtService;
    }

    @Test
    void firstTimeGoogleSignUpCreatesRoleScopedUsersAndAllowsBothRolesWithSameSub() throws Exception {
        UserRepository userRepo = mock(UserRepository.class);
        RefreshSessionRepository sessionRepo = mock(RefreshSessionRepository.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        AppProperties props = new AppProperties();
        JwtService jwtService = createJwtService();
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        AuthService authService = new AuthService(userRepo, sessionRepo, encoder, jwtService, props, verifier);

        List<User> storedUsers = new ArrayList<>();
        when(userRepo.findByGoogleSubAndRole(anyString(), any())).thenAnswer(inv -> {
            String sub = inv.getArgument(0);
            UserRole role = inv.getArgument(1);
            return storedUsers.stream()
                    .filter(u -> sub.equals(u.getGoogleSub()) && role == u.getRole())
                    .findFirst();
        });
        when(userRepo.findByEmailIgnoreCaseAndRole(anyString(), any())).thenReturn(Optional.empty());
        when(userRepo.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            if (u.getCreatedAt() == null) u.setCreatedAt(Instant.now());
            storedUsers.removeIf(existing -> existing.getId().equals(u.getId()));
            storedUsers.add(u);
            return u;
        });
        when(sessionRepo.save(any(RefreshSession.class))).thenAnswer(inv -> inv.getArgument(0));

        var googleUser = new GoogleTokenVerifier.GoogleUserInfo(
                "google-sub-123", "Aarav.Patel@example.com", true, "Aarav Patel", "https://example.com/avatar.png");
        when(verifier.verify("valid-token")).thenReturn(googleUser);

        GoogleAuthRequest driverReq = new GoogleAuthRequest();
        driverReq.setIdToken("valid-token");
        driverReq.setRole(UserRole.DRIVER);
        AuthResponse driverRes = authService.authenticateWithGoogle(driverReq);

        assertThat(driverRes.getUser().getRole()).isEqualTo(UserRole.DRIVER);
        assertThat(driverRes.getUser().getEmail()).isEqualTo("aarav.patel@example.com");
        assertThat(driverRes.getUser().isEmailVerified()).isTrue();
        assertThat(driverRes.getUser().getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(driverRes.getUser().isHasPassword()).isFalse();
        assertThat(driverRes.getUser().getMobileNumber()).isNull();

        GoogleAuthRequest passengerReq = new GoogleAuthRequest();
        passengerReq.setIdToken("valid-token");
        passengerReq.setRole(UserRole.PASSENGER);
        AuthResponse passengerRes = authService.authenticateWithGoogle(passengerReq);

        assertThat(passengerRes.getUser().getRole()).isEqualTo(UserRole.PASSENGER);
        assertThat(passengerRes.getUser().getId()).isNotEqualTo(driverRes.getUser().getId());
        assertThat(storedUsers).hasSize(2);

        // Returning login reuses existing driver account & rotates refresh session
        AuthResponse returningRes = authService.authenticateWithGoogle(driverReq);
        assertThat(returningRes.getUser().getId()).isEqualTo(driverRes.getUser().getId());
        assertThat(returningRes.getRefreshToken()).isNotEqualTo(driverRes.getRefreshToken());
        verify(sessionRepo, times(3)).save(any(RefreshSession.class));
    }

    @Test
    void linksExistingLocalAccountWithMatchingEmailAndRoleToLocalAndGoogle() throws Exception {
        UserRepository userRepo = mock(UserRepository.class);
        RefreshSessionRepository sessionRepo = mock(RefreshSessionRepository.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        AppProperties props = new AppProperties();
        JwtService jwtService = createJwtService();
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        AuthService authService = new AuthService(userRepo, sessionRepo, encoder, jwtService, props, verifier);

        User localUser = User.builder()
                .id(UUID.randomUUID())
                .fullName("Priya Verma")
                .mobileNumber("+919876543210")
                .email("priya@example.com")
                .passwordHash(encoder.encode("LocalPass@123"))
                .role(UserRole.PASSENGER)
                .authProvider(AuthProvider.LOCAL)
                .verificationStatus(VerificationStatus.UNVERIFIED)
                .createdAt(Instant.now())
                .build();

        when(userRepo.findByGoogleSubAndRole("google-sub-priya", UserRole.PASSENGER)).thenReturn(Optional.empty());
        when(userRepo.findByEmailIgnoreCaseAndRole("priya@example.com", UserRole.PASSENGER)).thenReturn(Optional.of(localUser));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sessionRepo.save(any(RefreshSession.class))).thenAnswer(inv -> inv.getArgument(0));

        when(verifier.verify("priya-token")).thenReturn(
                new GoogleTokenVerifier.GoogleUserInfo("google-sub-priya", "PRIYA@example.com", true, "Priya Verma", "https://example.com/p.png"));

        GoogleAuthRequest req = new GoogleAuthRequest();
        req.setIdToken("priya-token");
        req.setRole(UserRole.PASSENGER);
        AuthResponse res = authService.authenticateWithGoogle(req);

        assertThat(res.getUser().getId()).isEqualTo(localUser.getId());
        assertThat(res.getUser().getAuthProvider()).isEqualTo(AuthProvider.LOCAL_AND_GOOGLE);
        assertThat(res.getUser().isHasPassword()).isTrue();
        assertThat(res.getUser().isEmailVerified()).isTrue();
        assertThat(localUser.getGoogleSub()).isEqualTo("google-sub-priya");
    }

    @Test
    void googleOnlyAccountGuardsChangePasswordAndLocalLoginAndSupportsOptionalMobileUpdate() throws Exception {
        UserRepository userRepo = mock(UserRepository.class);
        RefreshSessionRepository sessionRepo = mock(RefreshSessionRepository.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        AppProperties props = new AppProperties();
        JwtService jwtService = createJwtService();
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        AuthService authService = new AuthService(userRepo, sessionRepo, encoder, jwtService, props, verifier);

        UUID userId = UUID.randomUUID();
        User googleOnly = User.builder()
                .id(userId)
                .fullName("Rohan Joshi")
                .email("rohan@example.com")
                .emailVerified(true)
                .googleSub("sub-rohan")
                .mobileNumber("+919811122233")
                .passwordHash(null)
                .authProvider(AuthProvider.GOOGLE)
                .role(UserRole.DRIVER)
                .verificationStatus(VerificationStatus.UNVERIFIED)
                .build();

        when(userRepo.findById(userId)).thenReturn(Optional.of(googleOnly));
        when(userRepo.findByMobileNumberAndRole("+919811122233", UserRole.DRIVER)).thenReturn(Optional.of(googleOnly));

        LoginRequest loginReq = new LoginRequest();
        loginReq.setMobileNumber("9811122233");
        loginReq.setPassword("anything");
        loginReq.setRole(UserRole.DRIVER);
        assertThatThrownBy(() -> authService.login(loginReq))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid mobile number or password");

        ChangePasswordRequest pwdReq = new ChangePasswordRequest();
        pwdReq.setCurrentPassword("old");
        pwdReq.setNewPassword("NewSecret@123");
        pwdReq.setConfirmPassword("NewSecret@123");
        assertThatThrownBy(() -> authService.changePassword(userId, pwdReq))
                .isInstanceOf(BadRequestException.class)
                .hasFieldOrPropertyWithValue("code", "GOOGLE_ACCOUNT_NO_PASSWORD");

        // Adding or updating an Indian mobile number on a Google profile works cleanly
        when(userRepo.existsByMobileNumberAndRole("+919822233344", UserRole.DRIVER)).thenReturn(false);
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        UpdateProfileRequest updateReq = new UpdateProfileRequest();
        updateReq.setFullName("Rohan Joshi Updated");
        updateReq.setMobileNumber("9822233344");
        var updated = authService.updateProfile(userId, updateReq);
        assertThat(updated.getMobileNumber()).isEqualTo("+919822233344");
        assertThat(updated.isHasPassword()).isFalse();
    }

    @Test
    void nimbusVerifierRejectsUnconfiguredClientIdAndBlankTokensWithoutNetworkCall() {
        AppProperties props = new AppProperties();
        NimbusGoogleTokenVerifier verifier = new NimbusGoogleTokenVerifier(props);

        assertThatThrownBy(() -> verifier.verify("some-token"))
                .isInstanceOf(ExternalServiceException.class)
                .hasFieldOrPropertyWithValue("code", "GOOGLE_OAUTH_NOT_CONFIGURED");

        props.getGoogleOauth().setClientId("123456.apps.googleusercontent.com");
        assertThatThrownBy(() -> verifier.verify("   "))
                .isInstanceOf(UnauthorizedException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_GOOGLE_TOKEN");
    }

    @Test
    void jwtAndStompConnectAcceptGoogleOnlyUserWithNullMobileNumber() throws Exception {
        JwtService jwtService = createJwtService();
        TripRepository tripRepo = mock(TripRepository.class);
        StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(jwtService, tripRepo);

        User googleDriver = User.builder()
                .id(UUID.randomUUID())
                .fullName("Google Driver")
                .email("driver@example.com")
                .mobileNumber(null)
                .role(UserRole.DRIVER)
                .authProvider(AuthProvider.GOOGLE)
                .build();

        String accessToken = jwtService.generateAccessToken(googleDriver);
        UserPrincipal parsed = jwtService.parseAccessToken(accessToken);
        assertThat(parsed.getId()).isEqualTo(googleDriver.getId());
        assertThat(parsed.getMobileNumber()).isNull();
        assertThat(parsed.getRole()).isEqualTo(UserRole.DRIVER);

        StompHeaderAccessor header = StompHeaderAccessor.create(StompCommand.CONNECT);
        header.setNativeHeader("Authorization", "Bearer " + accessToken);
        header.setLeaveMutable(true);
        Message<byte[]> connectMsg = MessageBuilder.createMessage(new byte[0], header.getMessageHeaders());
        Message<?> result = interceptor.preSend(connectMsg, null);
        assertThat(StompHeaderAccessor.wrap(result).getUser()).isNotNull();
    }

    @Nested
    @WebMvcTest(controllers = {AuthController.class, BusController.class, PassengerController.class})
    @Import({
            SecurityConfig.class,
            CorsConfig.class,
            AppProperties.class,
            JwtService.class,
            JwtAuthenticationFilter.class,
            RateLimitFilter.class,
            RateLimitService.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class
    })
    class GoogleAuthWebMvcTests {

        @Autowired private MockMvc mockMvc;
        @Autowired private JwtService jwtService;

        @MockitoBean private AuthService authService;
        @MockitoBean private BusService busService;
        @MockitoBean private RouteMatchingService routeMatchingService;
        @MockitoBean private TrackingService trackingService;
        @MockitoBean private HistoryService historyService;

        @Test
        void googleEndpointReturnsTokensCookieAndHandlesInvalidOrUnconfiguredErrors() throws Exception {
            UUID userId = UUID.randomUUID();
            AuthResponse authResponse = AuthResponse.builder()
                    .accessToken("jwt-access-token")
                    .refreshToken("raw-refresh-token")
                    .expiresInMs(900000)
                    .user(com.transport.dto.response.UserResponse.builder()
                            .id(userId)
                            .fullName("Ananya Google")
                            .email("ananya@example.com")
                            .emailVerified(true)
                            .authProvider(AuthProvider.GOOGLE)
                            .hasPassword(false)
                            .role(UserRole.PASSENGER)
                            .verificationStatus(VerificationStatus.UNVERIFIED)
                            .build())
                    .build();

            when(authService.authenticateWithGoogle(any(GoogleAuthRequest.class))).thenReturn(authResponse);

            mockMvc.perform(post("/api/v1/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-google-id-token\",\"role\":\"PASSENGER\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"))
                    .andExpect(jsonPath("$.data.user.authProvider").value("GOOGLE"))
                    .andExpect(jsonPath("$.data.user.hasPassword").value(false))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("rt_refresh=raw-refresh-token")));

            when(authService.authenticateWithGoogle(any(GoogleAuthRequest.class)))
                    .thenThrow(new UnauthorizedException("Invalid or expired Google ID token", "INVALID_GOOGLE_TOKEN"));

            mockMvc.perform(post("/api/v1/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"bad-token\",\"role\":\"DRIVER\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_GOOGLE_TOKEN"));

            when(authService.authenticateWithGoogle(any(GoogleAuthRequest.class)))
                    .thenThrow(new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_OAUTH_NOT_CONFIGURED",
                            "Google OAuth 2.0 is not configured on the backend."));

            mockMvc.perform(post("/api/v1/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-token\",\"role\":\"DRIVER\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("GOOGLE_OAUTH_NOT_CONFIGURED"));
        }

        @Test
        void googleUserJwtAuthenticatesProtectedRestEndpointsWithoutMobileNumber() throws Exception {
            User googleDriver = User.builder()
                    .id(UUID.randomUUID())
                    .fullName("Google Driver")
                    .email("gdriver@example.com")
                    .mobileNumber(null)
                    .role(UserRole.DRIVER)
                    .authProvider(AuthProvider.GOOGLE)
                    .build();
            String driverJwt = jwtService.generateAccessToken(googleDriver);

            when(authService.getProfile(googleDriver.getId())).thenReturn(
                    com.transport.dto.response.UserResponse.builder()
                            .id(googleDriver.getId())
                            .fullName("Google Driver")
                            .email("gdriver@example.com")
                            .authProvider(AuthProvider.GOOGLE)
                            .hasPassword(false)
                            .role(UserRole.DRIVER)
                            .build()
            );
            when(busService.getMyBuses(googleDriver.getId())).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverJwt))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.email").value("gdriver@example.com"))
                    .andExpect(jsonPath("$.data.hasPassword").value(false));

            mockMvc.perform(get("/api/v1/buses/my-buses")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverJwt))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }
}
