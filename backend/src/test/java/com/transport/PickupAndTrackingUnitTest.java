package com.transport;

import com.transport.config.AppProperties;
import com.transport.dto.request.BusRequest;
import com.transport.dto.request.CreatePickupRequestDto;
import com.transport.dto.request.StartPassengerTrackingRequest;
import com.transport.dto.response.BusResponse;
import com.transport.dto.response.EtaEstimateDto;
import com.transport.dto.response.PassengerTrackingResponse;
import com.transport.entity.*;
import com.transport.enums.*;
import com.transport.exception.BadRequestException;
import com.transport.exception.ConflictException;
import com.transport.repository.*;
import com.transport.service.*;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PickupAndTrackingUnitTest {

    @Mock private TrackingHistoryRepository trackingHistoryRepository;
    @Mock private TripRepository tripRepository;
    @Mock private UserRepository userRepository;
    @Mock private BusRepository busRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private RouteStopRepository routeStopRepository;
    @Mock private RouteSegmentRepository routeSegmentRepository;
    @Mock private ApprovedPickupPointRepository approvedPickupPointRepository;
    @Mock private ApprovedPickupZoneRepository approvedPickupZoneRepository;
    @Mock private PickupRequestRepository pickupRequestRepository;
    @Mock private GeoapifyService geoapifyService;
    @Mock private EtaService etaService;
    @Mock private TripEventPublisher eventPublisher;

    private AppProperties appProperties;
    private RouteMatchingService routeMatchingService;
    private TrackingService trackingService;
    private PickupService pickupService;
    private BusService busService;
    private RouteService routeService;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        routeMatchingService = new RouteMatchingService(
                tripRepository, routeSegmentRepository, routeStopRepository,
                approvedPickupPointRepository, approvedPickupZoneRepository,
                etaService, appProperties, eventPublisher);
        trackingService = new TrackingService(
                trackingHistoryRepository, tripRepository, userRepository,
                routeSegmentRepository, routeStopRepository, approvedPickupPointRepository,
                routeMatchingService, etaService, appProperties);
        pickupService = new PickupService(
                pickupRequestRepository, tripRepository, userRepository,
                routeSegmentRepository, routeMatchingService, appProperties, eventPublisher);
        busService = new BusService(busRepository, userRepository, tripRepository);
        routeService = new RouteService(
                routeRepository, routeStopRepository, routeSegmentRepository,
                approvedPickupPointRepository, approvedPickupZoneRepository,
                tripRepository, userRepository, geoapifyService);
    }

    @Test
    void trackingServiceResolvesLoopSecondPassWhenFirstVisitPassed() {
        Route route = Route.builder()
                .id(UUID.randomUUID())
                .routeName("Loop Corridor")
                .startName("Start")
                .destinationName("End")
                .startLat(22.70)
                .startLon(75.95)
                .destLat(22.90)
                .destLon(75.95)
                .distanceMeters(39500.0)
                .pickupPolicy(PickupPolicy.BOTH)
                .build();

        List<RouteSegment> loopSegments = List.of(
                seg(route, 0, 22.70, 75.95, 22.80, 75.95, 0, 11000),
                seg(route, 1, 22.80, 75.96, 22.82, 75.98, 11000, 14000),
                seg(route, 2, 22.82, 75.98, 22.84, 76.00, 14000, 17000),
                seg(route, 3, 22.84, 76.00, 22.86, 76.00, 17000, 19500),
                seg(route, 4, 22.86, 76.00, 22.85, 75.98, 19500, 22000),
                seg(route, 5, 22.85, 75.98, 22.83, 75.97, 22000, 24500),
                seg(route, 6, 22.83, 75.97, 22.80, 75.95, 24500, 28500),
                seg(route, 7, 22.80, 75.95, 22.90, 75.95, 28500, 39500)
        );
        String snapshot = GeometryUtils.serializeLines(List.of(List.of(
                List.of(75.95, 22.70), List.of(75.95, 22.90)
        )));
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .bus(Bus.builder().id(UUID.randomUUID()).busName("Loop Bus").registrationNumber("MP09LP0001").build())
                .route(route)
                .confirmedRouteSnapshot(snapshot)
                .routeVersion(1)
                .status(TripStatus.ACTIVE)
                .trackingStatus(TrackingStatus.LIVE)
                .routeDeviationStatus(RouteDeviationStatus.ON_ROUTE)
                .latestLat(22.855)
                .latestLon(75.99)
                .routeProgressMeters(20000.0)
                .startedAt(Instant.now())
                .build();

        when(tripRepository.findByIdWithDetails(trip.getId())).thenReturn(Optional.of(trip));
        when(routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId())).thenReturn(loopSegments);
        when(routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId())).thenReturn(List.of());
        when(approvedPickupPointRepository.findByRouteIdOrderByRouteProgressMetersAsc(route.getId())).thenReturn(List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(400).displayText("Approximately 7 mins").build());

        StartPassengerTrackingRequest req = new StartPassengerTrackingRequest();
        req.setTripId(trip.getId());
        req.setPickup(new com.transport.dto.request.CoordinateDto(22.80, 75.95, "Loop Junction"));
        req.setDestination(new com.transport.dto.request.CoordinateDto(22.90, 75.95, "End"));

        PassengerTrackingResponse resp = trackingService.getPublicLiveTrackingSnapshot(req);

        assertThat(resp.getPickupProgressMeters()).isGreaterThan(20000.0);
        assertThat(resp.getDestinationProgressMeters()).isGreaterThan(resp.getPickupProgressMeters());
    }

    @Test
    void pickupServiceRejectsOffRoutePickupWith400() {
        UUID passengerId = UUID.randomUUID();
        Route route = Route.builder().id(UUID.randomUUID()).build();
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .driver(User.builder().id(UUID.randomUUID()).build())
                .route(route)
                .status(TripStatus.ACTIVE)
                .routeProgressMeters(1000.0)
                .build();

        when(userRepository.findById(passengerId)).thenReturn(Optional.of(User.builder().id(passengerId).build()));
        when(tripRepository.findByIdWithDetails(trip.getId())).thenReturn(Optional.of(trip));
        when(routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId()))
                .thenReturn(List.of(seg(route, 0, 22.70, 75.85, 22.80, 75.85, 0, 11000)));

        CreatePickupRequestDto req = new CreatePickupRequestDto();
        req.setTripId(trip.getId());
        // ~15 km east, far outside 2500m corridor
        req.setLat(22.75);
        req.setLon(76.00);
        req.setPickupName("Far Off Route");

        assertThatThrownBy(() -> pickupService.createPickupRequest(passengerId, req))
                .isInstanceOf(BadRequestException.class)
                .extracting("code")
                .isEqualTo("PICKUP_OUT_OF_ROUTE_RANGE");
    }

    @Test
    void busAndRouteDeletionRejectOnlyWhenActiveTripExistsAndSoftDeleteWhenCompletedTripsExist() {
        UUID driverId = UUID.randomUUID();
        UUID busId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();

        Bus bus = Bus.builder()
                .id(busId)
                .busName("City Shuttle")
                .registrationNumber("MP13AB1234")
                .deleted(false)
                .build();
        Route route = Route.builder()
                .id(routeId)
                .routeName("Ujjain -> Indore")
                .deleted(false)
                .build();

        // Active trip blocks deletion
        when(busRepository.findByIdAndDriverIdAndDeletedFalse(busId, driverId)).thenReturn(Optional.of(bus));
        when(tripRepository.existsByBusIdAndStatus(busId, TripStatus.ACTIVE)).thenReturn(true);
        assertThatThrownBy(() -> busService.deleteBus(driverId, busId))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("BUS_IN_ACTIVE_TRIP");

        when(routeRepository.findByIdAndDriverIdAndDeletedFalse(routeId, driverId)).thenReturn(Optional.of(route));
        when(tripRepository.existsByRouteIdAndStatus(routeId, TripStatus.ACTIVE)).thenReturn(true);
        assertThatThrownBy(() -> routeService.deleteRoute(driverId, routeId))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("ROUTE_IN_ACTIVE_TRIP");

        // Ended/past trips allow soft deletion while preserving history
        when(tripRepository.existsByBusIdAndStatus(busId, TripStatus.ACTIVE)).thenReturn(false);
        busService.deleteBus(driverId, busId);
        assertThat(bus.isDeleted()).isTrue();
        assertThat(bus.getDeletedAt()).isNotNull();
        verify(busRepository).save(bus);

        when(tripRepository.existsByRouteIdAndStatus(routeId, TripStatus.ACTIVE)).thenReturn(false);
        routeService.deleteRoute(driverId, routeId);
        assertThat(route.isDeleted()).isTrue();
        assertThat(route.getDeletedAt()).isNotNull();
        verify(routeRepository).save(route);
    }

    @Test
    void driverCanRegisterOneActiveBusAndReRegisterOnlyAfterSoftDelete() {
        UUID driverId = UUID.randomUUID();
        User driver = User.builder().id(driverId).fullName("Ramesh Sharma").role(UserRole.DRIVER).build();
        when(userRepository.findById(driverId)).thenReturn(Optional.of(driver));

        BusRequest firstReq = new BusRequest();
        firstReq.setBusName("Malwa Express");
        firstReq.setRegistrationNumber("MP09AB1234");

        BusRequest secondReq = new BusRequest();
        secondReq.setBusName("City Shuttle");
        secondReq.setRegistrationNumber("MP13CD5678");

        UUID firstBusId = UUID.randomUUID();
        when(busRepository.existsByDriverIdAndDeletedFalse(driverId)).thenReturn(false);
        when(busRepository.existsByRegistrationNumberAndDeletedFalse("MP09AB1234")).thenReturn(false);
        when(busRepository.save(any(Bus.class))).thenAnswer(inv -> {
            Bus saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(firstBusId);
            }
            return saved;
        });

        BusResponse firstCreated = busService.createBus(driverId, firstReq);
        assertThat(firstCreated.getId()).isEqualTo(firstBusId);
        assertThat(firstCreated.getRegistrationNumber()).isEqualTo("MP09AB1234");

        // Second bus blocked while first bus is active
        when(busRepository.existsByDriverIdAndDeletedFalse(driverId)).thenReturn(true);
        assertThatThrownBy(() -> busService.createBus(driverId, secondReq))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("DRIVER_BUS_LIMIT_REACHED");

        // Soft-delete first bus, then allow new registration
        Bus activeBus = Bus.builder()
                .id(firstBusId)
                .driver(driver)
                .busName("Malwa Express")
                .registrationNumber("MP09AB1234")
                .deleted(false)
                .build();
        when(busRepository.findByIdAndDriverIdAndDeletedFalse(firstBusId, driverId))
                .thenReturn(Optional.of(activeBus));
        when(tripRepository.existsByBusIdAndStatus(firstBusId, TripStatus.ACTIVE)).thenReturn(false);

        busService.deleteBus(driverId, firstBusId);
        assertThat(activeBus.isDeleted()).isTrue();

        when(busRepository.existsByDriverIdAndDeletedFalse(driverId)).thenReturn(false);
        when(busRepository.existsByRegistrationNumberAndDeletedFalse("MP13CD5678")).thenReturn(false);
        BusResponse reCreated = busService.createBus(driverId, secondReq);
        assertThat(reCreated.getRegistrationNumber()).isEqualTo("MP13CD5678");
    }

    private RouteSegment seg(Route r, int order, double lat1, double lon1, double lat2, double lon2, double startM, double endM) {
        return RouteSegment.builder()
                .id(UUID.randomUUID())
                .route(r)
                .segmentOrder(order)
                .startLat(lat1)
                .startLon(lon1)
                .endLat(lat2)
                .endLon(lon2)
                .distanceMeters(endM - startM)
                .cumulativeStartDistance(startM)
                .cumulativeEndDistance(endM)
                .estimatedDurationSeconds((endM - startM) / 10.0)
                .build();
    }
}
