package com.transport;

import com.transport.config.AppProperties;
import com.transport.dto.request.GpsLocationUpdateRequest;
import com.transport.dto.response.TripLocationEvent;
import com.transport.entity.*;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.repository.LocationHistoryRepository;
import com.transport.repository.RouteSegmentRepository;
import com.transport.repository.TripRepository;
import com.transport.service.LocationService;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    @Mock private TripRepository tripRepository;
    @Mock private RouteSegmentRepository routeSegmentRepository;
    @Mock private LocationHistoryRepository locationHistoryRepository;
    @Mock private TripEventPublisher eventPublisher;

    private LocationService locationService;
    private UUID driverId;
    private UUID tripId;
    private Trip activeTrip;

    @BeforeEach
    void setUp() {
        locationService = new LocationService(
                tripRepository, routeSegmentRepository, locationHistoryRepository, new AppProperties(), eventPublisher);
        driverId = UUID.randomUUID();
        tripId = UUID.randomUUID();

        Route route = Route.builder().id(UUID.randomUUID()).build();
        activeTrip = Trip.builder()
                .id(tripId)
                .driver(User.builder().id(driverId).build())
                .route(route)
                .status(TripStatus.ACTIVE)
                .trackingStatus(TrackingStatus.LIVE)
                .latestLocation(GeometryUtils.createPoint(22.72, 75.85))
                .lastUpdatedAt(Instant.now().minusSeconds(4))
                .lastSequenceNumber(5L)
                .trackingSessionId("sess-1")
                .currentSegmentIndex(0)
                .routeProgressMeters(100.0)
                .build();

        LineString ls = GeometryUtils.factory().createLineString(new Coordinate[]{
                new Coordinate(75.85, 22.70), new Coordinate(75.85, 22.80)
        });
        ls.setSRID(4326);
        RouteSegment seg = RouteSegment.builder()
                .route(route)
                .segmentOrder(0)
                .segmentGeometry(ls)
                .distanceMeters(11000.0)
                .cumulativeStartDistance(0.0)
                .cumulativeEndDistance(11000.0)
                .estimatedDurationSeconds(900.0)
                .build();

        lenient().when(tripRepository.findByIdWithDetails(tripId)).thenReturn(Optional.of(activeTrip));
        lenient().when(routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId())).thenReturn(List.of(seg));
        lenient().when(locationHistoryRepository.existsByTripIdAndTrackingSessionIdAndSequenceNumber(any(), any(), anyLong()))
                .thenReturn(false);
    }

    @Test
    void shouldAcceptValidGpsUpdateAndPublishBroadcast() {
        when(tripRepository.atomicUpdateLocation(anyString(), anyDouble(), anyDouble(), any(), any(), any(), any(),
                anyLong(), anyString(), anyString(), anyDouble(), anyInt(), anyString())).thenReturn(1);

        TripLocationEvent evt = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7204).lon(75.8501).accuracy(12.0).speed(10.0).heading(0.0)
                .sequenceNumber(6L).trackingSessionId("sess-1").clientTimestamp(Instant.now()).build());

        assertThat(evt.isAccepted()).isTrue();
        assertThat(evt.getRouteDeviationStatus()).isEqualTo(RouteDeviationStatus.ON_ROUTE);
        verify(eventPublisher).publishLocation(eq(tripId), any());
    }

    @Test
    void shouldRejectPoorAccuracyDuplicateSequenceAndUnrealisticJump() {
        TripLocationEvent poorAcc = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7204).lon(75.8501).accuracy(450.0).sequenceNumber(6L).trackingSessionId("sess-1").build());
        assertThat(poorAcc.isAccepted()).isFalse();
        assertThat(poorAcc.getRejectionReason()).isEqualTo("POOR_GPS_ACCURACY");

        TripLocationEvent outOfOrder = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7204).lon(75.8501).accuracy(10.0).sequenceNumber(4L).trackingSessionId("sess-1").build());
        assertThat(outOfOrder.isAccepted()).isFalse();
        assertThat(outOfOrder.getRejectionReason()).isEqualTo("DUPLICATE_OR_OUT_OF_ORDER_SEQUENCE");

        // 50km jump in 4 seconds -> rejected
        TripLocationEvent jump = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(23.20).lon(75.85).accuracy(10.0).sequenceNumber(6L).trackingSessionId("sess-1").build());
        assertThat(jump.isAccepted()).isFalse();
        assertThat(jump.getRejectionReason()).isEqualTo("UNREALISTIC_GPS_JUMP");
    }

    @Test
    void shouldTreatNearbyCorridorGpsWithUrbanAccuracyAsSlightDeviationNotOffRoute() {
        when(tripRepository.atomicUpdateLocation(anyString(), anyDouble(), anyDouble(), any(), any(), any(), any(),
                anyLong(), anyString(), anyString(), anyDouble(), anyInt(), anyString())).thenReturn(1);

        // ~313 m east of 75.8500 with 148 m accuracy -> SLIGHT_DEVIATION (not OFF_ROUTE)
        TripLocationEvent slight = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7204).lon(75.8530).accuracy(148.0).speed(8.0).heading(0.0)
                .sequenceNumber(6L).trackingSessionId("sess-1").clientTimestamp(Instant.now()).build());
        assertThat(slight.isAccepted()).isTrue();
        assertThat(slight.getRouteDeviationStatus()).isEqualTo(RouteDeviationStatus.SLIGHT_DEVIATION);

        // ~900 m east of 75.8500 -> OFF_ROUTE
        TripLocationEvent offRoute = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7204).lon(75.8590).accuracy(20.0).speed(8.0).heading(0.0)
                .sequenceNumber(7L).trackingSessionId("sess-1").clientTimestamp(Instant.now()).build());
        assertThat(offRoute.isAccepted()).isTrue();
        assertThat(offRoute.getRouteDeviationStatus()).isEqualTo(RouteDeviationStatus.OFF_ROUTE);
    }

    @Test
    void shouldAcceptClockSkewedGpsUsingServerTimeAndDampMinorBackwardJitter() {
        when(tripRepository.atomicUpdateLocation(anyString(), anyDouble(), anyDouble(), any(), any(), any(), any(),
                anyLong(), anyString(), anyString(), anyDouble(), anyInt(), anyString())).thenReturn(1);

        // Phone clock drifted by 2 hours, but valid seq=6 -> accepted using server timestamp
        activeTrip.setRouteProgressMeters(2500.0);
        TripLocationEvent skewed = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.7222).lon(75.8500).accuracy(15.0).speed(5.0).heading(0.0)
                .sequenceNumber(6L).trackingSessionId("sess-1")
                .clientTimestamp(Instant.now().minusSeconds(7200)).build());
        assertThat(skewed.isAccepted()).isTrue();
        // ~2450m projected vs 2500m previous -> <80m jitter damped back to 2500.0m, not REVERSING
        assertThat(skewed.getRouteProgressMeters()).isEqualTo(2500.0);
        assertThat(skewed.getRouteDeviationStatus()).isEqualTo(RouteDeviationStatus.ON_ROUTE);
    }

    @Test
    void shouldNotTriggerReversingFromSingleOppositeHeadingPingWithoutHistoryTrend() {
        when(tripRepository.atomicUpdateLocation(anyString(), anyDouble(), anyDouble(), any(), any(), any(), any(),
                anyLong(), anyString(), anyString(), anyDouble(), anyInt(), anyString())).thenReturn(1);
        when(locationHistoryRepository.findTop10ByTripIdOrderByRecordedAtDesc(tripId)).thenReturn(List.of(
                LocationHistory.builder()
                        .location(GeometryUtils.createPoint(22.74, 75.85))
                        .heading(0.0)
                        .speed(10.0)
                        .build()
        ));

        activeTrip.setRouteProgressMeters(5000.0);
        TripLocationEvent noisyPing = locationService.processGpsUpdate(driverId, tripId, GpsLocationUpdateRequest.builder()
                .lat(22.72).lon(75.85).accuracy(15.0).speed(8.0).heading(180.0)
                .sequenceNumber(6L).trackingSessionId("sess-1").build());

        assertThat(noisyPing.isAccepted()).isTrue();
        assertThat(noisyPing.getRouteDeviationStatus()).isNotEqualTo(RouteDeviationStatus.REVERSING);
    }
}
