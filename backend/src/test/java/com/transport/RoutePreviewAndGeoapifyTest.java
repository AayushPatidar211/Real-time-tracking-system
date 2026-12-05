package com.transport;

import com.transport.config.AppProperties;
import com.transport.config.CorsConfig;
import com.transport.config.GeoapifyConfig;
import com.transport.config.SecurityConfig;
import com.transport.controller.RouteController;
import com.transport.dto.request.CoordinateDto;
import com.transport.dto.request.RoutePreviewRequest;
import com.transport.dto.response.GeoapifyRouteOptionDto;
import com.transport.dto.response.RoutePreviewResponse;
import com.transport.entity.User;
import com.transport.enums.PickupPolicy;
import com.transport.enums.UserRole;
import com.transport.exception.BadRequestException;
import com.transport.repository.*;
import com.transport.security.JwtAuthenticationFilter;
import com.transport.security.RateLimitFilter;
import com.transport.security.RestAccessDeniedHandler;
import com.transport.security.RestAuthenticationEntryPoint;
import com.transport.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = RouteController.class)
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
class RoutePreviewAndGeoapifyTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private RouteService routeService;

    private String driverBearerToken() {
        User driver = User.builder()
                .id(UUID.randomUUID())
                .fullName("Test Driver")
                .mobileNumber("9876543210")
                .role(UserRole.DRIVER)
                .active(true)
                .build();
        return "Bearer " + jwtService.generateAccessToken(driver);
    }

    @Test
    void buildRoutingUriUsesSingleEncodedPipeAndLatLonOrder() {
        GeoapifyConfig cfg = new GeoapifyConfig();
        cfg.setApiKey("test-secret-key");
        GeoapifyService svc = new GeoapifyService(cfg, new ObjectMapper());

        List<CoordinateDto> waypoints = List.of(
                CoordinateDto.builder().lat(22.7196).lon(75.8577).name("Indore").build(),
                CoordinateDto.builder().lat(23.1765).lon(75.7849).name("Ujjain").build()
        );

        URI withKey = svc.buildRoutingUri(waypoints, "drive", true, true);
        String raw = withKey.toString();
        assertTrue(raw.contains("waypoints=22.719600,75.857700%7C23.176500,75.784900"), raw);
        assertFalse(raw.contains("%257C"), "URI must not double-encode pipe delimiter: " + raw);
        assertTrue(raw.contains("alternatives=2"), raw);

        URI sanitized = svc.buildRoutingUri(waypoints, "drive", true, false);
        assertFalse(sanitized.toString().contains("apiKey"), "Sanitized URL must not expose apiKey");
    }

    @Test
    void previewRouteValidatesCoordinateBoundsAndSameOriginDestination() {
        GeoapifyService geoapifyService = mock(GeoapifyService.class);
        RouteService realRouteService = new RouteService(
                mock(RouteRepository.class),
                mock(RouteStopRepository.class),
                mock(RouteSegmentRepository.class),
                mock(ApprovedPickupPointRepository.class),
                mock(ApprovedPickupZoneRepository.class),
                mock(TripRepository.class),
                mock(UserRepository.class),
                geoapifyService
        );

        RoutePreviewRequest samePointReq = new RoutePreviewRequest();
        samePointReq.setStart(CoordinateDto.builder().lat(23.2599).lon(77.4126).name("Bhopal").build());
        samePointReq.setDestination(CoordinateDto.builder().lat(23.2599).lon(77.4126).name("Bhopal").build());

        BadRequestException sameEx = assertThrows(BadRequestException.class,
                () -> realRouteService.previewRoute(samePointReq));
        assertEquals("IDENTICAL_ORIGIN_DESTINATION", sameEx.getCode());

        RoutePreviewRequest nanReq = new RoutePreviewRequest();
        nanReq.setStart(CoordinateDto.builder().lat(Double.NaN).lon(77.4126).name("Bad").build());
        nanReq.setDestination(CoordinateDto.builder().lat(22.7196).lon(75.8577).name("Indore").build());
        BadRequestException nanEx = assertThrows(BadRequestException.class,
                () -> realRouteService.previewRoute(nanReq));
        assertEquals("INVALID_COORDINATES", nanEx.getCode());
    }

    @Test
    void previewEndpointRejectsMissingAndInvalidCoordinatesWithMeaningfulErrors() throws Exception {
        String token = driverBearerToken();

        // Missing origin
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "destination": {"lat": 23.1765, "lon": 75.7849, "name": "Ujjain"}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Missing destination
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "start": {"lat": 22.7196, "lon": 75.8577, "name": "Indore"}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Invalid latitude (> 90)
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "start": {"lat": 120.0, "lon": 75.8577, "name": "Invalid Lat"},
                                  "destination": {"lat": 23.1765, "lon": 75.7849, "name": "Ujjain"}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Latitude must be between -90 and 90"));

        // Invalid longitude (< -180)
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "start": {"lat": 22.7196, "lon": -200.0, "name": "Invalid Lon"},
                                  "destination": {"lat": 23.1765, "lon": 75.7849, "name": "Ujjain"}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Longitude must be between -180 and 180"));
    }

    @Test
    void previewEndpointReturnsRouteOptionsForValidIndianCoordinates() throws Exception {
        String token = driverBearerToken();
        when(routeService.previewRoute(any(RoutePreviewRequest.class))).thenReturn(
                RoutePreviewResponse.builder()
                        .startName("Bhopal")
                        .destinationName("Indore")
                        .routeOptions(List.of(GeoapifyRouteOptionDto.builder()
                                .index(0)
                                .distanceMeters(193500.0)
                                .estimatedDurationSeconds(12600)
                                .geometryType("LineString")
                                .coordinates(List.of(List.of(List.of(77.4126, 23.2599), List.of(75.8577, 22.7196))))
                                .build()))
                        .build()
        );

        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "start": {"lat": 23.2599, "lon": 77.4126, "name": "Bhopal"},
                                  "destination": {"lat": 22.7196, "lon": 75.8577, "name": "Indore"},
                                  "pickupPolicy": "BOTH",
                                  "alternatives": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.startName").value("Bhopal"))
                .andExpect(jsonPath("$.data.destinationName").value("Indore"))
                .andExpect(jsonPath("$.data.routeOptions[0].distanceMeters").value(193500.0));
    }
}
