package com.transport;

import com.transport.dto.request.BusRequest;
import com.transport.dto.request.CoordinateDto;
import com.transport.dto.request.GpsLocationUpdateRequest;
import com.transport.dto.request.PassengerSearchRequest;
import com.transport.dto.request.RegisterRequest;
import com.transport.dto.request.StartTripRequest;
import com.transport.entity.Route;
import com.transport.entity.RouteSegment;
import com.transport.entity.User;
import com.transport.enums.PickupPolicy;
import com.transport.enums.UserRole;
import com.transport.exception.ConflictException;
import com.transport.repository.RouteRepository;
import com.transport.repository.RouteSegmentRepository;
import com.transport.repository.UserRepository;
import com.transport.service.AuthService;
import com.transport.service.BusService;
import com.transport.service.LocationService;
import com.transport.service.RouteMatchingService;
import com.transport.service.TripService;
import com.transport.util.GeometryUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class MysqlSpatialIntegrationTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.0.46");

    @Autowired private AuthService authService;
    @Autowired private BusService busService;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteSegmentRepository routeSegmentRepository;
    @Autowired private TripService tripService;
    @Autowired private LocationService locationService;
    @Autowired private RouteMatchingService routeMatchingService;
    @Autowired private UserRepository userRepository;

    @Test
    void shouldExecuteFlywayMigrationsGeneratedUniqueIndexesSearchMatchingAndAtomicGpsUpdates() {
        RegisterRequest reg = new RegisterRequest();
        reg.setFullName("Vikram Driver");
        reg.setMobileNumber("9893012345");
        reg.setPassword("Password@123");
        reg.setConfirmPassword("Password@123");
        reg.setRole(UserRole.DRIVER);
        var auth = authService.register(reg);

        BusRequest busReq = new BusRequest();
        busReq.setBusName("Indore Express");
        busReq.setRegistrationNumber("MP09XY9876");
        var bus = busService.createBus(auth.getUser().getId(), busReq);

        User driver = userRepository.findById(auth.getUser().getId()).orElseThrow();
        List<List<List<Double>>> lines = List.of(List.of(
                List.of(75.8577, 22.7196),
                List.of(75.9500, 22.8500),
                List.of(75.7849, 23.1765)
        ));
        Route route = routeRepository.save(Route.builder()
                .driver(driver)
                .routeName("Indore - Ujjain")
                .startName("Indore")
                .startLat(22.7196)
                .startLon(75.8577)
                .destinationName("Ujjain")
                .destLat(23.1765)
                .destLon(75.7849)
                .routeGeometry(GeometryUtils.serializeLines(lines))
                .distanceMeters(55000.0)
                .estimatedDurationSeconds(4200)
                .pickupPolicy(PickupPolicy.BOTH)
                .confirmed(true)
                .routeVersion(1)
                .build());
        routeSegmentRepository.saveAll(List.of(
                RouteSegment.builder()
                        .route(route).segmentOrder(0)
                        .startLat(22.7196).startLon(75.8577).endLat(22.8500).endLon(75.9500)
                        .distanceMeters(17300.0).cumulativeStartDistance(0.0).cumulativeEndDistance(17300.0)
                        .estimatedDurationSeconds(1500.0).build(),
                RouteSegment.builder()
                        .route(route).segmentOrder(1)
                        .startLat(22.8500).startLon(75.9500).endLat(23.1765).endLon(75.7849)
                        .distanceMeters(37700.0).cumulativeStartDistance(17300.0).cumulativeEndDistance(55000.0)
                        .estimatedDurationSeconds(2700.0).build()
        ));

        StartTripRequest startReq = new StartTripRequest();
        startReq.setBusId(bus.getId());
        startReq.setRouteId(route.getId());
        startReq.setLat(22.7196);
        startReq.setLon(75.8577);
        startReq.setAccuracy(15.0);
        startReq.setTrackingSessionId("it-sess-1");
        var trip = tripService.startTrip(driver.getId(), startReq);

        // Duplicate active trip must be rejected by virtual-column unique constraint
        assertThatThrownBy(() -> tripService.startTrip(driver.getId(), startReq))
                .isInstanceOf(ConflictException.class);

        // Pure-Java route search matches the active trip without DB spatial functions
        PassengerSearchRequest searchReq = new PassengerSearchRequest();
        searchReq.setPickup(CoordinateDto.builder().lat(22.8500).lon(75.9500).name("Mid").build());
        searchReq.setDestination(CoordinateDto.builder().lat(23.1765).lon(75.7849).name("Ujjain").build());
        var matches = routeMatchingService.searchAvailableBuses(null, searchReq);
        assertThat(matches).extracting("tripId").contains(trip.getId());

        // Atomic GPS update accepts seq=1 and rejects stale seq=1
        var evt1 = locationService.processGpsUpdate(driver.getId(), trip.getId(), GpsLocationUpdateRequest.builder()
                .lat(22.7250).lon(75.8620).accuracy(12.0).speed(10.0)
                .sequenceNumber(1L).trackingSessionId("it-sess-1").clientTimestamp(Instant.now()).build());
        assertThat(evt1.isAccepted()).isTrue();

        var stale = locationService.processGpsUpdate(driver.getId(), trip.getId(), GpsLocationUpdateRequest.builder()
                .lat(22.7200).lon(75.8580).accuracy(10.0).speed(10.0)
                .sequenceNumber(1L).trackingSessionId("it-sess-1").clientTimestamp(Instant.now()).build());
        assertThat(stale.isAccepted()).isFalse();
    }
}
