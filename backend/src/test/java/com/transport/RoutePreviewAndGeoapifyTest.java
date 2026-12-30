package com.transport;

import com.transport.config.AppProperties;
import com.transport.config.CorsConfig;
import com.transport.config.GeoapifyConfig;
import com.transport.config.MySqlSrid4326GeometryJdbcType;
import com.transport.config.SecurityConfig;
import com.transport.controller.RouteController;
import com.transport.dto.request.CoordinateDto;
import com.transport.dto.request.RoutePreviewRequest;
import com.transport.dto.response.GeoapifyRouteOptionDto;
import com.transport.dto.response.RoutePreviewResponse;
import com.transport.entity.*;
import com.transport.enums.UserRole;
import com.transport.exception.BadRequestException;
import com.transport.exception.ExternalServiceException;
import com.transport.repository.*;
import com.transport.security.JwtAuthenticationFilter;
import com.transport.security.RateLimitFilter;
import com.transport.security.RestAccessDeniedHandler;
import com.transport.security.RestAuthenticationEntryPoint;
import com.transport.service.*;
import com.transport.util.GeometryUtils;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.mapping.BasicValue;
import org.hibernate.spatial.JTSGeometryJavaType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
                .mobileNumber("+919876543210")
                .role(UserRole.DRIVER)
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

    @Test
    void previewEndpointDifferentiatesGeoapifyApiFailures() throws Exception {
        String token = driverBearerToken();
        String validBody = """
                {
                  "start": {"lat": 23.2599, "lon": 77.4126, "name": "Bhopal"},
                  "destination": {"lat": 22.7196, "lon": 75.8577, "name": "Indore"}
                }
                """;

        when(routeService.previewRoute(any(RoutePreviewRequest.class))).thenThrow(
                new ExternalServiceException(HttpStatus.BAD_GATEWAY, "GEOAPIFY_AUTH_ERROR",
                        "Geoapify rejected the backend API credentials (HTTP 401)."));
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("GEOAPIFY_AUTH_ERROR"));

        when(routeService.previewRoute(any(RoutePreviewRequest.class))).thenThrow(
                new ExternalServiceException(HttpStatus.TOO_MANY_REQUESTS, "GEOAPIFY_QUOTA_EXCEEDED",
                        "Geoapify upstream quota limit exceeded."));
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("GEOAPIFY_QUOTA_EXCEEDED"));

        when(routeService.previewRoute(any(RoutePreviewRequest.class))).thenThrow(
                new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE, "GEOAPIFY_UNAVAILABLE",
                        "Unable to reach Geoapify location service."));
        mockMvc.perform(post("/api/v1/routes/preview")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("GEOAPIFY_UNAVAILABLE"));
    }

    @Test
    void mysqlSpatialJdbcTypeWritesLatLonOrderInWkbAndIsResolvedByHibernate() throws Exception {
        var pt = GeometryUtils.createPoint(22.7196, 75.8577);
        var binder = MySqlSrid4326GeometryJdbcType.INSTANCE.getBinder(JTSGeometryJavaType.POINT_INSTANCE);
        PreparedStatement ps = mock(PreparedStatement.class);
        binder.bind(ps, pt, 1, null);
        ArgumentCaptor<byte[]> cap = ArgumentCaptor.forClass(byte[].class);
        verify(ps).setBytes(eq(1), cap.capture());
        ByteBuffer bb = ByteBuffer.wrap(cap.getValue()).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(4326, bb.getInt(0));
        assertEquals(75.8577, bb.getDouble(9), 1e-6, "First MYSQL_WKB ordinate must be longitude for MySQL SRID 4326");
        assertEquals(22.7196, bb.getDouble(17), 1e-6, "Second MYSQL_WKB ordinate must be latitude for MySQL SRID 4326");

        var reg = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", MySQLDialect.class.getName())
                .applySetting("hibernate.connection.driver_class", "com.mysql.cj.jdbc.Driver")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
                .build();
        try {
            var meta = new MetadataSources(reg)
                    .addAnnotatedClass(User.class)
                    .addAnnotatedClass(Route.class)
                    .addAnnotatedClass(RouteStop.class)
                    .addAnnotatedClass(RouteSegment.class)
                    .addAnnotatedClass(ApprovedPickupPoint.class)
                    .addAnnotatedClass(ApprovedPickupZone.class)
                    .buildMetadata();
            BasicValue bv = (BasicValue) meta.getEntityBinding(Route.class.getName())
                    .getProperty("startLocation").getValue();
            assertEquals(MySqlSrid4326GeometryJdbcType.class, bv.resolve().getJdbcType().getClass());
        } finally {
            StandardServiceRegistryBuilder.destroy(reg);
        }
    }
}
