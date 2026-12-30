package com.transport.security;

import com.transport.dto.response.ErrorResponse;
import com.transport.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }
        String clientIp = resolveClientIp(request);
        boolean allowed;
        if (path.startsWith("/api/v1/auth/login")
                || path.startsWith("/api/v1/auth/register")
                || path.startsWith("/api/v1/auth/google")) {
            allowed = rateLimitService.tryConsumeAuth(clientIp);
        } else if (path.startsWith("/api/v1/locations/tiles/")) {
            allowed = true; // Tiles use dedicated server-side caching & Geoapify throttling
        } else if (path.startsWith("/api/v1/locations/")) {
            allowed = rateLimitService.tryConsumeGeoapifyClient(clientIp);
        } else if (path.startsWith("/api/v1/passenger/search")) {
            allowed = rateLimitService.tryConsumeSearch(clientIp);
        } else {
            allowed = rateLimitService.tryConsumeGeneralApi(clientIp);
        }

        if (!allowed) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), ErrorResponse.builder()
                    .success(false)
                    .message("Too many requests. Please slow down and try again shortly.")
                    .code("RATE_LIMIT_EXCEEDED")
                    .timestamp(Instant.now())
                    .build());
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
