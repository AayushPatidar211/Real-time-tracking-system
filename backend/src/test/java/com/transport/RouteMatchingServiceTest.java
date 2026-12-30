package com.transport;

import com.transport.config.AppProperties;
import com.transport.dto.response.AvailableBusResponse;
import com.transport.dto.response.EtaEstimateDto;
import com.transport.entity.*;
import com.transport.enums.*;
import com.transport.repository.*;
import com.transport.service.EtaService;
import com.transport.service.RouteMatchingService;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.LineString;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteMatchingServiceTest {

    @Mock private TripRepository tripRepository;
    @Mock private RouteSegmentRepository routeSegmentRepository;
    @Mock private RouteStopRepository routeStopRepository;
    @Mock private ApprovedPickupPointRepository approvedPickupPointRepository;
    @Mock private ApprovedPickupZoneRepository approvedPickupZoneRepository;
    @Mock private EtaService etaService;
    @Mock private TripEventPublisher eventPublisher;

    private RouteMatchingService routeMatchingService;
    private AppProperties appProperties;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        routeMatchingService = new RouteMatchingService(
                tripRepository,
                routeSegmentRepository,
                routeStopRepository,
                approvedPickupPointRepository,
                approvedPickupZoneRepository,
                etaService,
                appProperties,
                eventPublisher
        );
    }

    @Test
    void shouldMatchIntermediatePickupAndDestinationAlongConfirmedRoute() {
        Route route = createStraightRoute(PickupPolicy.FIXED_STOPS);
        List<RouteSegment> segments = createStraightSegments(route);
        List<RouteStop> stops = List.of(
                createStop(route, "Dewas Bypass", 22.80, 75.95, 1, 13000.0, true, true),
                createStop(route, "Ujjain Stand", 23.00, 75.95, 2, 35000.0, true, true)
        );
        Trip trip = createActiveTrip(route, 22.72, 75.95, 4000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, stops, List.of(), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(720).displayText("Approximately 12 mins").build());

        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.8005, 75.9502, 23.0002, 75.9501, 600.0, 800.0);

        assertThat(result).isPresent();
        assertThat(result.get().getEligiblePickupName()).isEqualTo("Dewas Bypass");
        assertThat(result.get().getPickupEligibilityStatus()).isEqualTo("ELIGIBLE");
    }

    @Test
    void shouldRejectBusThatAlreadyPassedPickup() {
        Route route = createStraightRoute(PickupPolicy.FIXED_STOPS);
        List<RouteSegment> segments = createStraightSegments(route);
        List<RouteStop> stops = List.of(
                createStop(route, "Dewas Bypass", 22.80, 75.95, 1, 13000.0, true, true),
                createStop(route, "Ujjain Stand", 23.00, 75.95, 2, 35000.0, true, true)
        );
        // Bus is at 20,000 m, already 7,000 m past Dewas Bypass (13,000 m)
        Trip trip = createActiveTrip(route, 22.86, 75.95, 20000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, stops, List.of(), List.of());

        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.80, 75.95, 23.00, 75.95, 600.0, 800.0);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldRejectDestinationBeforePickupReverseDirection() {
        Route route = createStraightRoute(PickupPolicy.BOTH);
        List<RouteSegment> segments = createStraightSegments(route);
        Trip trip = createActiveTrip(route, 22.71, 75.95, 1000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, List.of(), List.of(), List.of());

        // Passenger wants to travel South (22.90 -> 22.75) while bus goes North (22.70 -> 23.00)
        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.90, 75.95, 22.75, 75.95, 600.0, 800.0);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldRejectOffRouteBus() {
        Route route = createStraightRoute(PickupPolicy.BOTH);
        Trip trip = createActiveTrip(route, 22.75, 76.10, 5000.0, RouteDeviationStatus.OFF_ROUTE);

        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.80, 75.95, 23.00, 75.95, 600.0, 800.0);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldRejectFixedStopsWhenNoStopIsNearPickup() {
        Route route = createStraightRoute(PickupPolicy.FIXED_STOPS);
        List<RouteSegment> segments = createStraightSegments(route);
        List<RouteStop> stops = List.of(
                createStop(route, "Ujjain Stand", 23.00, 75.95, 1, 35000.0, true, true)
        );
        Trip trip = createActiveTrip(route, 22.72, 75.95, 2000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, stops, List.of(), List.of());

        // Passenger is on the road at 22.80, but there is NO fixed stop near 22.80
        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.80, 75.95, 23.00, 75.95, 600.0, 800.0);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldRequireConfirmationForFlexiblePickupAwayFromApprovedPoint() {
        Route route = createStraightRoute(PickupPolicy.FLEXIBLE_PICKUP);
        List<RouteSegment> segments = createStraightSegments(route);
        ApprovedPickupPoint approved = ApprovedPickupPoint.builder()
                .id(UUID.randomUUID())
                .route(route)
                .locationName("Sanwer Road Bay")
                .location(GeometryUtils.createPoint(22.80, 75.95))
                .routeProgressMeters(13000.0)
                .pickupAllowed(true)
                .dropoffAllowed(false)
                .approvalStatus(ApprovalStatus.APPROVED)
                .build();
        Trip trip = createActiveTrip(route, 22.72, 75.95, 2000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, List.of(), List.of(approved), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(600).displayText("Approximately 10 mins").build());

        // Passenger is ~100m away from approved point (could be opposite highway side)
        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.8009, 75.9505, 23.00, 75.95, 600.0, 800.0);

        assertThat(result).isPresent();
        assertThat(result.get().getPickupEligibilityStatus()).isEqualTo("CONFIRMATION_REQUIRED");
        assertThat(result.get().isDriverAcknowledgementRequired()).isTrue();
    }

    @Test
    void shouldHandleRouteLoopsWhenFirstVisitPassedAndSecondVisitApproaching() {
        Route route = createStraightRoute(PickupPolicy.FLEXIBLE_PICKUP);
        // Loop segments: 0: (22.70->22.80), 1: (22.80->22.85), 2: (22.85->22.80), 3: (22.80->22.90)
        List<RouteSegment> loopSegments = List.of(
                seg(route, 0, 22.70, 75.95, 22.80, 75.95, 0, 11000),
                seg(route, 1, 22.80, 75.95, 22.85, 75.95, 11000, 16500),
                seg(route, 2, 22.85, 75.95, 22.80, 75.95, 16500, 22000),
                seg(route, 3, 22.80, 75.95, 22.90, 75.95, 22000, 33000)
        );
        // Wait: segments 0 and 2/3 are grouped separately by index gap if separated; add extra loop segments so gap > 5
        List<RouteSegment> wideLoop = List.of(
                seg(route, 0, 22.70, 75.95, 22.80, 75.95, 0, 11000),
                seg(route, 1, 22.80, 75.96, 22.82, 75.98, 11000, 14000),
                seg(route, 2, 22.82, 75.98, 22.84, 76.00, 14000, 17000),
                seg(route, 3, 22.84, 76.00, 22.86, 76.00, 17000, 19500),
                seg(route, 4, 22.86, 76.00, 22.85, 75.98, 19500, 22000),
                seg(route, 5, 22.85, 75.98, 22.83, 75.97, 22000, 24500),
                seg(route, 6, 22.83, 75.97, 22.80, 75.95, 24500, 28500),
                seg(route, 7, 22.80, 75.95, 22.90, 75.95, 28500, 39500)
        );
        // Bus is at segment 4 (progress 20,000 m), past first visit (11,000 m) but approaching second visit (28,500 m)
        Trip trip = createActiveTrip(route, 22.855, 75.99, 20000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), wideLoop, List.of(), List.of(), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(500).displayText("Approximately 8 mins").build());

        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.80, 75.95, 22.90, 75.95, 600.0, 800.0);

        assertThat(result).isPresent();
        assertThat(result.get().getPickupProgressMeters()).isGreaterThan(20000.0);
    }

    @Test
    void shouldMatchIntermediateTownWithinSearchRadiusOnBothPolicyRouteWithoutStop() {
        Route route = createStraightRoute(PickupPolicy.BOTH);
        List<RouteSegment> segments = createStraightSegments(route);
        Trip trip = createActiveTrip(route, 22.71, 75.95, 1000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, List.of(), List.of(), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(900).displayText("Approximately 15 mins").build());

        // Town centroid ~1.4 km off highway corridor (lon 75.9635 vs 75.9500)
        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.82, 75.9635, 23.00, 75.95, 2500.0, 2500.0);

        assertThat(result).isPresent();
        assertThat(result.get().getPickupEligibilityStatus()).isEqualTo("CONFIRMATION_REQUIRED");
        assertThat(result.get().isDriverAcknowledgementRequired()).isTrue();
    }

    @Test
    void shouldMatchFixedStopsWhenBoardingAtRouteOriginBeforeDeparture() {
        Route route = createStraightRoute(PickupPolicy.FIXED_STOPS);
        List<RouteSegment> segments = createStraightSegments(route);
        Trip trip = createActiveTrip(route, 22.70, 75.95, 50.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, List.of(), List.of(), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(1800).displayText("Approximately 30 mins").build());

        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.7005, 75.9502, 23.00, 75.95, 2500.0, 2500.0);

        assertThat(result).isPresent();
        assertThat(result.get().getEligiblePickupName()).isEqualTo("Indore");
        assertThat(result.get().getPickupEligibilityStatus()).isEqualTo("ELIGIBLE");
    }

    @Test
    void shouldGroupDenseCorridorSegmentsIntoSingleMinimumPickingClosestPoint() {
        Route route = createStraightRoute(PickupPolicy.BOTH);
        // 30 dense north-bound segments (~200m each along lon 75.95 from lat 22.70 to 22.754)
        List<RouteSegment> denseSegments = new java.util.ArrayList<>();
        double latStep = 0.0018;
        for (int i = 0; i < 30; i++) {
            double lat1 = 22.70 + i * latStep;
            double lat2 = lat1 + latStep;
            denseSegments.add(seg(route, i, lat1, 75.95, lat2, 75.95, i * 200.0, (i + 1) * 200.0));
        }

        // Passenger is ~100m east of segment 15 (lat 22.7279, ~3100m along route)
        double targetLat = 22.70 + 15 * latStep + 0.0009;
        List<RouteMatchingService.SegmentProjection> minima =
                routeMatchingService.findLocalMinimumProjections(targetLat, 75.9510, denseSegments, 2500.0);

        assertThat(minima).hasSize(1);
        assertThat(minima.get(0).segmentIndex()).isEqualTo(15);
        assertThat(minima.get(0).progressMeters()).isBetween(2950.0, 3250.0);
    }

    @Test
    void shouldKeepFixedStopBoardingAsEligibleWhenDestinationIsRoadsideOnBothPolicy() {
        Route route = createStraightRoute(PickupPolicy.BOTH);
        List<RouteSegment> segments = createStraightSegments(route);
        List<RouteStop> stops = List.of(
                createStop(route, "Dewas Bypass", 22.80, 75.95, 1, 13000.0, true, false)
        );
        Trip trip = createActiveTrip(route, 22.72, 75.95, 4000.0, RouteDeviationStatus.ON_ROUTE);

        mockRouteData(route.getId(), segments, stops, List.of(), List.of());
        when(etaService.calculateEta(any(), any(), any(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(EtaEstimateDto.builder().etaAvailable(true).etaSeconds(700).displayText("Approximately 12 mins").build());

        // Passenger boards at Dewas Bypass fixed stop and drops at flexible roadside point (22.92), far from endpoint
        Optional<AvailableBusResponse> result = routeMatchingService.evaluateTripMatch(
                trip, 22.8003, 75.9502, 22.92, 75.9502, 600.0, 800.0);

        assertThat(result).isPresent();
        assertThat(result.get().getEligiblePickupName()).isEqualTo("Dewas Bypass");
        assertThat(result.get().getPickupEligibilityStatus()).isEqualTo("ELIGIBLE");
        assertThat(result.get().isDriverAcknowledgementRequired()).isFalse();
    }

    private void mockRouteData(
            UUID routeId,
            List<RouteSegment> segments,
            List<RouteStop> stops,
            List<ApprovedPickupPoint> points,
            List<ApprovedPickupZone> zones
    ) {
        when(routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(routeId)).thenReturn(segments);
        when(routeStopRepository.findByRouteIdOrderByStopOrderAsc(routeId)).thenReturn(stops);
        when(approvedPickupPointRepository.findByRouteIdOrderByRouteProgressMetersAsc(routeId)).thenReturn(points);
        when(approvedPickupZoneRepository.findByRouteId(routeId)).thenReturn(zones);
    }

    private Route createStraightRoute(PickupPolicy policy) {
        return Route.builder()
                .id(UUID.randomUUID())
                .driver(User.builder().id(UUID.randomUUID()).fullName("Driver").role(UserRole.DRIVER).build())
                .routeName("Indore - Ujjain")
                .startName("Indore")
                .startLocation(GeometryUtils.createPoint(22.70, 75.95))
                .destinationName("Ujjain")
                .destinationLocation(GeometryUtils.createPoint(23.00, 75.95))
                .routeGeometry(GeometryUtils.createLineStringFromLonLat(List.of(
                        List.of(75.95, 22.70), List.of(75.95, 23.00)
                )))
                .distanceMeters(35000.0)
                .estimatedDurationSeconds(3600)
                .pickupPolicy(policy)
                .confirmed(true)
                .routeVersion(1)
                .build();
    }

    private List<RouteSegment> createStraightSegments(Route route) {
        return List.of(
                seg(route, 0, 22.70, 75.95, 22.80, 75.95, 0, 13000),
                seg(route, 1, 22.80, 75.95, 22.90, 75.95, 13000, 24000),
                seg(route, 2, 22.90, 75.95, 23.00, 75.95, 24000, 35000)
        );
    }

    private RouteSegment seg(Route r, int order, double lat1, double lon1, double lat2, double lon2, double startM, double endM) {
        LineString ls = GeometryUtils.factory().createLineString(new Coordinate[]{
                new Coordinate(lon1, lat1), new Coordinate(lon2, lat2)
        });
        ls.setSRID(4326);
        return RouteSegment.builder()
                .id(UUID.randomUUID())
                .route(r)
                .segmentOrder(order)
                .segmentGeometry(ls)
                .distanceMeters(endM - startM)
                .cumulativeStartDistance(startM)
                .cumulativeEndDistance(endM)
                .estimatedDurationSeconds((endM - startM) / 10.0)
                .build();
    }

    private RouteStop createStop(Route r, String name, double lat, double lon, int order, double prog, boolean pickup, boolean dropoff) {
        return RouteStop.builder()
                .id(UUID.randomUUID())
                .route(r)
                .stopName(name)
                .location(GeometryUtils.createPoint(lat, lon))
                .stopOrder(order)
                .routeProgressMeters(prog)
                .pickupAllowed(pickup)
                .dropoffAllowed(dropoff)
                .estimatedStopDurationSeconds(60)
                .build();
    }

    private Trip createActiveTrip(Route r, double lat, double lon, double progress, RouteDeviationStatus dev) {
        return Trip.builder()
                .id(UUID.randomUUID())
                .driver(r.getDriver())
                .bus(Bus.builder().id(UUID.randomUUID()).busName("Malwa Express").registrationNumber("MP09AB1234").build())
                .route(r)
                .confirmedRouteSnapshot(r.getRouteGeometry())
                .routeVersion(1)
                .status(TripStatus.ACTIVE)
                .trackingStatus(TrackingStatus.LIVE)
                .startedAt(Instant.now())
                .lastUpdatedAt(Instant.now())
                .latestLocation(GeometryUtils.createPoint(lat, lon))
                .latestSpeed(11.0)
                .routeProgressMeters(progress)
                .routeDeviationStatus(dev)
                .build();
    }
}
