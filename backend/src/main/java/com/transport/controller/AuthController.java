package com.transport.controller;

import com.transport.config.AppProperties;
import com.transport.dto.request.*;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.AuthResponse;
import com.transport.dto.response.UserResponse;
import com.transport.exception.ExternalServiceException;
import com.transport.security.UserPrincipal;
import com.transport.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String REFRESH_COOKIE_NAME = "rt_refresh";

    private final AuthService authService;
    private final AppProperties appProperties;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResponse response = authService.register(request);
        attachRefreshCookie(httpRequest, httpResponse, response.getRefreshToken());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created successfully", response));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResponse response = authService.login(request);
        attachRefreshCookie(httpRequest, httpResponse, response.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleAuth(
            @Valid @RequestBody GoogleAuthRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResponse response = authService.authenticateWithGoogle(request);
        attachRefreshCookie(httpRequest, httpResponse, response.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.ok("Signed in with Google", response));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @RequestBody(required = false) RefreshTokenRequest body,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String token = extractRefreshToken(body, httpRequest);
        AuthResponse response = authService.refresh(token);
        attachRefreshCookie(httpRequest, httpResponse, response.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.ok("Session refreshed", response));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) RefreshTokenRequest body,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String token = extractRefreshToken(body, httpRequest);
        authService.logout(token);
        clearRefreshCookie(httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully", null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getProfile(principal.getId())));
    }

    @PatchMapping("/profile")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Profile updated", authService.updateProfile(principal.getId(), request)));
    }

    @PatchMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        authService.changePassword(principal.getId(), request);
        clearRefreshCookie(httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Password changed successfully. Please log in again.", null));
    }

    @PostMapping({"/otp/send", "/otp/verify", "/forgot-password", "/reset-password"})
    public ResponseEntity<ApiResponse<Void>> otpEndpoints() {
        if (!authService.isOtpEnabled()) {
            throw new ExternalServiceException(
                    HttpStatus.NOT_IMPLEMENTED,
                    "OTP_DISABLED",
                    "SMS OTP verification is disabled (OTP_ENABLED=false). Mobile-only password recovery is disabled.");
        }
        throw new ExternalServiceException(
                HttpStatus.NOT_IMPLEMENTED,
                "OTP_PROVIDER_UNCONFIGURED",
                "OTP is enabled, but no genuine SMS provider has been configured.");
    }

    private String extractRefreshToken(RefreshTokenRequest body, HttpServletRequest request) {
        if (body != null && body.getRefreshToken() != null && !body.getRefreshToken().isBlank()) {
            return body.getRefreshToken();
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private void attachRefreshCookie(HttpServletRequest request, HttpServletResponse response, String token) {
        boolean secure = request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(secure)
                .path("/api/v1/auth")
                .maxAge(appProperties.getJwt().getRefreshExpirationMs() / 1000)
                .sameSite(secure ? "None" : "Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletRequest request, HttpServletResponse response) {
        boolean secure = request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .path("/api/v1/auth")
                .maxAge(0)
                .sameSite(secure ? "None" : "Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
