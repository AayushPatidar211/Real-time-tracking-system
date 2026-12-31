package com.transport;

import com.transport.config.AppProperties;
import com.transport.config.CorsConfig;
import com.transport.config.SecurityConfig;
import com.transport.controller.AuthController;
import com.transport.controller.BusController;
import com.transport.controller.LocationController;
import com.transport.controller.PassengerController;
import com.transport.controller.PickupController;
import com.transport.dto.response.BusResponse;
import com.transport.dto.response.PassengerTrackingResponse;
import com.transport.entity.User;
import com.transport.enums.PassengerTrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.enums.UserRole;
import com.transport.exception.ConflictException;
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

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        BusController.class,
        PassengerController.class,
        PickupController.class,
        LocationController.class
})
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
class AuthAndBusSecurityMockMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private AuthService authService;
    @MockitoBean private BusService busService;
    @MockitoBean private RouteMatchingService routeMatchingService;
    @MockitoBean private TrackingService trackingService;
    @MockitoBean private HistoryService historyService;
    @MockitoBean private PickupService pickupService;
    @MockitoBean private GeoapifyService geoapifyService;

    @Test
    void shouldRejectUnauthenticatedAccessToProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/buses/my-buses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/v1/passenger/history"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/v1/passenger/tracking/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"" + UUID.randomUUID() + "\",\"pickup\":{\"lat\":22.7,\"lon\":75.8},\"destination\":{\"lat\":23.1,\"lon\":75.7}}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/pickup-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"" + UUID.randomUUID() + "\",\"lat\":22.7,\"lon\":75.8}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAllowGuestAccessToPublicSearchLiveTrackingAndLocationAutocomplete() throws Exception {
        UUID tripId = UUID.randomUUID();
        when(routeMatchingService.searchAvailableBuses(isNull(), any())).thenReturn(List.of());
        when(geoapifyService.autocomplete(any(), any(), any())).thenReturn(List.of());
        when(trackingService.getPublicLiveTrackingSnapshot(any())).thenReturn(
                PassengerTrackingResponse.builder()
                        .trackingId(null)
                        .tripId(tripId)
                        .busName("City Express")
                        .registrationNumber("MP09AB1234")
                        .trackingLifecycleStatus(PassengerTrackingStatus.TRACKING)
                        .tripStatus(TripStatus.ACTIVE)
                        .build()
        );

        mockMvc.perform(post("/api/v1/passenger/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickup\":{\"lat\":22.7,\"lon\":75.8},\"destination\":{\"lat\":23.1,\"lon\":75.7}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/v1/passenger/public/live-tracking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"" + tripId + "\",\"pickup\":{\"lat\":22.7,\"lon\":75.8},\"destination\":{\"lat\":23.1,\"lon\":75.7}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.trackingId").doesNotExist())
                .andExpect(jsonPath("$.data.busName").value("City Express"))
                .andExpect(jsonPath("$.data.driverEmail").doesNotExist())
                .andExpect(jsonPath("$.data.driverMobileNumber").doesNotExist());

        mockMvc.perform(get("/api/v1/locations/autocomplete").param("text", "Indore"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void shouldEnforceDriverAndPassengerRolesStrictly() throws Exception {
        User passenger = User.builder().id(UUID.randomUUID()).mobileNumber("+919876543210").role(UserRole.PASSENGER).build();
        User driver = User.builder().id(UUID.randomUUID()).mobileNumber("+919876543211").role(UserRole.DRIVER).build();

        String passengerToken = jwtService.generateAccessToken(passenger);
        String driverToken = jwtService.generateAccessToken(driver);

        // Passenger cannot access driver bus endpoints
        mockMvc.perform(get("/api/v1/buses/my-buses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + passengerToken))
                .andExpect(status().isForbidden());

        // Driver cannot access passenger search endpoints
        mockMvc.perform(post("/api/v1/passenger/search")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickup\":{\"lat\":22.7,\"lon\":75.8},\"destination\":{\"lat\":23.1,\"lon\":75.7}}"))
                .andExpect(status().isForbidden());

        // Driver can access own buses
        when(busService.getMyBuses(driver.getId())).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/buses/my-buses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void shouldRejectRemovedOtpAndForgotPasswordEndpoints() throws Exception {
        mockMvc.perform(post("/api/v1/auth/otp/send"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/forgot-password"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturn201OnFirstBusAnd409WhenDriverAlreadyHasActiveBus() throws Exception {
        User driver = User.builder().id(UUID.randomUUID()).mobileNumber("+919876543211").role(UserRole.DRIVER).build();
        String driverToken = jwtService.generateAccessToken(driver);

        when(busService.createBus(any(), any()))
                .thenReturn(BusResponse.builder()
                        .id(UUID.randomUUID())
                        .driverId(driver.getId())
                        .busName("Malwa Express")
                        .registrationNumber("MP09AB1234")
                        .build())
                .thenThrow(new ConflictException(
                        "You can only register one active bus at a time. Please delete your existing bus before adding a new one.",
                        "DRIVER_BUS_LIMIT_REACHED"));

        mockMvc.perform(post("/api/v1/buses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busName\":\"Malwa Express\",\"registrationNumber\":\"MP09AB1234\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/v1/buses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busName\":\"City Shuttle\",\"registrationNumber\":\"MP13CD5678\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("DRIVER_BUS_LIMIT_REACHED"))
                .andExpect(jsonPath("$.message").value(
                        "You can only register one active bus at a time. Please delete your existing bus before adding a new one."));
    }
}
