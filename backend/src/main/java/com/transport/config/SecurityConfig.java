package com.transport.config;

import com.transport.security.JwtAuthenticationFilter;
import com.transport.security.RateLimitFilter;
import com.transport.security.RestAccessDeniedHandler;
import com.transport.security.RestAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final CorsConfigurationSource corsConfigurationSource;
    private final AppProperties appProperties;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> {
                    auth
                            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                            .requestMatchers(
                                    "/api/v1/auth/register",
                                    "/api/v1/auth/login",
                                    "/api/v1/auth/google",
                                    "/api/v1/auth/refresh",
                                    "/api/v1/auth/logout",
                                    "/api/v1/auth/otp/**",
                                    "/api/v1/auth/forgot-password",
                                    "/api/v1/auth/reset-password"
                            ).permitAll()
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/locations/tiles/**",
                                    "/api/v1/locations/map-config",
                                    "/api/v1/locations/autocomplete",
                                    "/api/v1/locations/geocode",
                                    "/api/v1/locations/reverse",
                                    "/api/v1/locations/places"
                            ).permitAll()
                            .requestMatchers(HttpMethod.POST, "/api/v1/locations/walking-route").permitAll()
                            .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                            .requestMatchers("/ws/**").permitAll();

                    if (appProperties.getSwagger().isEnabled()) {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }

                    var guestOrPassenger = AuthorizationManagers.anyOf(
                            AuthorityAuthorizationManager.hasRole("PASSENGER"),
                            AuthorityAuthorizationManager.hasRole("ANONYMOUS")
                    );

                    auth
                            .requestMatchers("/api/v1/buses/**", "/api/v1/routes/**", "/api/v1/trips/**").hasRole("DRIVER")
                            .requestMatchers(HttpMethod.POST,
                                    "/api/v1/passenger/search",
                                    "/api/v1/passenger/public/live-tracking"
                            ).access(guestOrPassenger)
                            .requestMatchers(HttpMethod.GET, "/api/v1/passenger/public/trips/**").access(guestOrPassenger)
                            .requestMatchers("/api/v1/passenger/**").hasRole("PASSENGER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/pickup-requests").hasRole("PASSENGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/pickup-requests/*/cancel").hasRole("PASSENGER")
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/pickup-requests/*/respond").hasRole("DRIVER")
                            .requestMatchers(HttpMethod.GET, "/api/v1/pickup-requests/my-requests").hasAnyRole("DRIVER", "PASSENGER")
                            .anyRequest().authenticated();
                })
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
