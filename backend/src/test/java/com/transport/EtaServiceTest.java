package com.transport;

import com.transport.config.AppProperties;
import com.transport.dto.response.EtaEstimateDto;
import com.transport.entity.Route;
import com.transport.entity.RouteSegment;
import com.transport.entity.RouteStop;
import com.transport.entity.Trip;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.repository.LocationHistoryRepository;
import com.transport.service.EtaService;
import com.transport.util.GeometryUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.LineString;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class EtaServiceTest {

    @Mock
    private LocationHistoryRepository locationHistoryRepository;

    private EtaService etaService;
    private AppProperties appProperties;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        etaService = new EtaService(locationHistoryRepository, appProperties);
        lenient().when(locationHistoryRepository.findTop10ByTripIdOrderByRecordedAtDesc(any())).thenReturn(List.of());
    }

    @Test
    void shouldCalculateRoadBasedEtaAndIncludePlannedStopDelays() {
        Route route = Route.builder().id(UUID.randomUUID()).build();
        List<RouteSegment> segments = List.of(
                seg(route, 0, 0, 5000, 500),
                seg(route, 1, 5000, 10000, 500)
        );
        List<RouteStop> stops = List.of(
                RouteStop.builder().routeProgressMeters(5000.0).estimatedStopDurationSeconds(120).build()
        );
        Trip trip = baseTrip(TrackingStatus.LIVE, RouteDeviationStatus.ON_ROUTE, 10.0, 20.0);

        EtaEstimateDto eta = etaService.calculateEta(trip, segments, stops, 1000.0, 9000.0, 10000.0);

        assertThat(eta.isEtaAvailable()).isTrue();
        assertThat(eta.getRemainingRoadDistanceMeters()).isCloseTo(8000.0, org.assertj.core.data.Offset.offset(1.0));
        assertThat(eta.getEtaSeconds()).isGreaterThan(700);
        assertThat(eta.getDisplayText()).contains("Approximately");
    }

    @Test
    void shouldHandleZeroSpeedStationaryBusWithoutDivisionByZero() {
        Route route = Route.builder().id(UUID.randomUUID()).build();
        List<RouteSegment> segments = List.of(seg(route, 0, 0, 5000, 500));
        Trip trip = baseTrip(TrackingStatus.LIVE, RouteDeviationStatus.ON_ROUTE, 0.0, 15.0);

        EtaEstimateDto eta = etaService.calculateEta(trip, segments, List.of(), 0.0, 5000.0, 5000.0);

        assertThat(eta.isEtaAvailable()).isTrue();
        assertThat(eta.isStationary()).isTrue();
        assertThat(eta.getDisplayText()).contains("bus stopped");
    }

    @Test
    void shouldSuppressEtaWhenTrackingUnavailableOrOffRouteOrPoorAccuracy() {
        Route route = Route.builder().id(UUID.randomUUID()).build();
        List<RouteSegment> segments = List.of(seg(route, 0, 0, 5000, 500));

        EtaEstimateDto unavailable = etaService.calculateEta(
                baseTrip(TrackingStatus.UNAVAILABLE, RouteDeviationStatus.ON_ROUTE, 10.0, 15.0),
                segments, List.of(), 0.0, 5000.0, 5000.0);
        assertThat(unavailable.isEtaAvailable()).isFalse();

        EtaEstimateDto offRoute = etaService.calculateEta(
                baseTrip(TrackingStatus.LIVE, RouteDeviationStatus.OFF_ROUTE, 10.0, 15.0),
                segments, List.of(), 0.0, 5000.0, 5000.0);
        assertThat(offRoute.isEtaAvailable()).isFalse();

        EtaEstimateDto poorAccuracy = etaService.calculateEta(
                baseTrip(TrackingStatus.LIVE, RouteDeviationStatus.ON_ROUTE, 10.0, 400.0),
                segments, List.of(), 0.0, 5000.0, 5000.0);
        assertThat(poorAccuracy.isEtaAvailable()).isFalse();
    }

    private Trip baseTrip(TrackingStatus ts, RouteDeviationStatus dev, Double speed, Double accuracy) {
        return Trip.builder()
                .id(UUID.randomUUID())
                .routeVersion(1)
                .status(TripStatus.ACTIVE)
                .trackingStatus(ts)
                .routeDeviationStatus(dev)
                .latestLocation(GeometryUtils.createPoint(22.75, 75.85))
                .latestSpeed(speed)
                .latestAccuracy(accuracy)
                .lastUpdatedAt(Instant.now())
                .build();
    }

    private RouteSegment seg(Route r, int order, double startM, double endM, double durSec) {
        LineString ls = GeometryUtils.factory().createLineString(new Coordinate[]{
                new Coordinate(75.85, 22.70), new Coordinate(75.85, 22.75)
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
                .estimatedDurationSeconds(durSec)
                .build();
    }
}
