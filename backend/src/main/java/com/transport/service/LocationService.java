package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.GpsLocationUpdateRequest;
import com.transport.dto.response.TripLocationEvent;
import com.transport.dto.response.TripStatusEvent;
import com.transport.entity.LocationHistory;
import com.transport.entity.RouteSegment;
import com.transport.entity.Trip;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.exception.BadRequestException;
import com.transport.exception.ForbiddenException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.LocationHistoryRepository;
import com.transport.repository.RouteSegmentRepository;
import com.transport.repository.TripRepository;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class LocationService {

    private final TripRepository tripRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final LocationHistoryRepository locationHistoryRepository;
    private final AppProperties appProperties;
    private final TripEventPublisher eventPublisher;

    @Transactional
    public TripLocationEvent processGpsUpdate(UUID driverId, UUID tripId, GpsLocationUpdateRequest request) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));

        if (!trip.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You are not authorized to send location updates for this trip");
        }
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("Location updates are only accepted for active trips", "TRIP_NOT_ACTIVE");
        }

        double lat = request.getLat();
        double lon = request.getLon();
        if (!GeometryUtils.isValidCoordinate(lat, lon)) {
            return rejectedEvent(tripId, request, "INVALID_COORDINATES");
        }

        AppProperties.Tracking cfg = appProperties.getTracking();
        if (request.getAccuracy() != null && request.getAccuracy() > cfg.getMaxAccuracyMeters()) {
            return rejectedEvent(tripId, request, "POOR_GPS_ACCURACY");
        }

        if (request.getSpeed() != null && (request.getSpeed() < 0 || request.getSpeed() > cfg.getMaxSpeedMps() * 1.25)) {
            return rejectedEvent(tripId, request, "INVALID_SPEED");
        }

        Instant now = Instant.now();
        if (request.getClientTimestamp() != null) {
            long skewMs = Math.abs(Duration.between(request.getClientTimestamp(), now).toMillis());
            if (skewMs > cfg.getMaxClockSkewMs()) {
                log.warn("Clock skew detected on trip {} (skewMs={}ms); falling back to server timestamp.", tripId, skewMs);
            }
        }

        String sessionId = request.getTrackingSessionId().trim();
        long seq = request.getSequenceNumber();
        if (sessionId.equals(trip.getTrackingSessionId()) && seq <= trip.getLastSequenceNumber()) {
            return rejectedEvent(tripId, request, "DUPLICATE_OR_OUT_OF_ORDER_SEQUENCE");
        }
        if (locationHistoryRepository.existsByTripIdAndTrackingSessionIdAndSequenceNumber(tripId, sessionId, seq)) {
            return rejectedEvent(tripId, request, "REPLAYED_GPS_EVENT");
        }

        // Sudden GPS jump / unrealistic speed detection
        double dtSeconds = -1.0;
        if (trip.getLatestLocation() != null && trip.getLastUpdatedAt() != null) {
            double prevLat = trip.getLatestLocation().getY();
            double prevLon = trip.getLatestLocation().getX();
            double distMeters = GeometryUtils.haversineMeters(prevLat, prevLon, lat, lon);
            dtSeconds = Math.max(0.5, Duration.between(trip.getLastUpdatedAt(), now).toMillis() / 1000.0);
            double impliedSpeed = distMeters / dtSeconds;
            if (distMeters > cfg.getMaxJumpMeters() && impliedSpeed > cfg.getMaxSpeedMps()) {
                log.warn("Rejected GPS jump on trip {}: {} m in {} s ({} m/s)", tripId, distMeters, dtSeconds, impliedSpeed);
                return rejectedEvent(tripId, request, "UNREALISTIC_GPS_JUMP");
            }
        }

        List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(trip.getRoute().getId());
        double effectiveMaxDeviation = effectiveMaxDeviationMeters(request.getAccuracy());
        double maxForwardDeltaMeters = dtSeconds > 0 ? dtSeconds * cfg.getMaxSpeedMps() + 300.0 : -1.0;
        boolean allowReversingStatus = hasConfirmedReversingTrend(
                tripId, lat, lon, request.getHeading(), request.getSpeed(), segments);
        SegmentMatchResult match = matchOntoSegments(
                lat, lon, request.getHeading(), request.getSpeed(),
                segments, trip.getCurrentSegmentIndex(), trip.getRouteProgressMeters(),
                effectiveMaxDeviation, maxForwardDeltaMeters, allowReversingStatus);

        TrackingStatus previousTrackingStatus = trip.getTrackingStatus();
        int updatedRows = tripRepository.atomicUpdateLocation(
                tripId.toString(),
                lat,
                lon,
                request.getSpeed(),
                request.getHeading(),
                request.getAccuracy(),
                now,
                seq,
                sessionId,
                TrackingStatus.LIVE.name(),
                match.progressMeters(),
                match.segmentIndex(),
                match.deviationStatus().name()
        );

        if (updatedRows == 0) {
            return rejectedEvent(tripId, request, "STALE_CONCURRENT_UPDATE");
        }

        locationHistoryRepository.save(LocationHistory.builder()
                .trip(trip)
                .location(GeometryUtils.createPoint(lat, lon))
                .accuracy(request.getAccuracy())
                .speed(request.getSpeed())
                .heading(request.getHeading())
                .recordedAt(now)
                .sequenceNumber(seq)
                .trackingSessionId(sessionId)
                .build());

        TripLocationEvent event = TripLocationEvent.builder()
                .tripId(tripId)
                .lat(lat)
                .lon(lon)
                .speed(request.getSpeed())
                .heading(request.getHeading())
                .accuracy(request.getAccuracy())
                .trackingStatus(TrackingStatus.LIVE)
                .routeProgressMeters(match.progressMeters())
                .currentSegmentIndex(match.segmentIndex())
                .routeDeviationStatus(match.deviationStatus())
                .lastUpdatedAt(now)
                .sequenceNumber(seq)
                .trackingSessionId(sessionId)
                .accepted(true)
                .build();

        eventPublisher.publishLocation(tripId, event);

        if (previousTrackingStatus != TrackingStatus.LIVE) {
            eventPublisher.publishTrackingStatus(tripId, TripStatusEvent.builder()
                    .tripId(tripId)
                    .status(TripStatus.ACTIVE)
                    .trackingStatus(TrackingStatus.LIVE)
                    .message("Live GPS tracking restored")
                    .timestamp(now)
                    .build());
            eventPublisher.notifySearchWatchers("TRACKING_RESTORED", tripId);
        }

        return event;
    }

    /**
     * Adjusts allowed route deviation by bounded GPS horizontal accuracy so normal browser/urban
     * GPS uncertainty (~100-150 m) near a route corridor is not falsely flagged as OFF_ROUTE.
     */
    public double effectiveMaxDeviationMeters(Double accuracyMeters) {
        double base = appProperties.getTracking().getMaxRouteDeviationMeters();
        if (accuracyMeters == null || !Double.isFinite(accuracyMeters) || accuracyMeters <= 0.0) {
            return base;
        }
        return base + Math.min(accuracyMeters, 150.0);
    }

    public SegmentMatchResult matchOntoSegments(
            double lat,
            double lon,
            Double heading,
            Double speed,
            List<RouteSegment> segments,
            int previousSegmentIndex,
            double previousProgressMeters,
            double maxDeviationMeters
    ) {
        return matchOntoSegments(
                lat, lon, heading, speed, segments, previousSegmentIndex,
                previousProgressMeters, maxDeviationMeters, -1.0, false);
    }

    public SegmentMatchResult matchOntoSegments(
            double lat,
            double lon,
            Double heading,
            Double speed,
            List<RouteSegment> segments,
            int previousSegmentIndex,
            double previousProgressMeters,
            double maxDeviationMeters,
            double maxForwardDeltaMeters,
            boolean allowReversingStatus
    ) {
        if (segments == null || segments.isEmpty()) {
            return new SegmentMatchResult(0, 0.0, 0.0, RouteDeviationStatus.ON_ROUTE);
        }

        int bestIdx = previousSegmentIndex;
        double bestScore = Double.MAX_VALUE;
        double bestPerpDist = Double.MAX_VALUE;
        double bestProgress = previousProgressMeters;
        double bestSegBearing = 0.0;

        boolean hasReliableHeading = heading != null && speed != null && speed > 1.5;

        for (int i = 0; i < segments.size(); i++) {
            RouteSegment seg = segments.get(i);
            Coordinate[] coords = seg.getSegmentGeometry().getCoordinates();
            double[] proj = GeometryUtils.projectPointOntoSegment(
                    lat, lon, coords[0].y, coords[0].x, coords[1].y, coords[1].x);
            double perpDist = proj[1];
            double segBearing = proj[3];
            double candidateProgress = seg.getCumulativeStartDistance() + proj[0] * seg.getDistanceMeters();

            // Distance-based continuity bias reduces incorrect snapping at loops/intersections/parallel roads
            double continuityPenalty = 0.0;
            if (previousProgressMeters > 0.0 && candidateProgress + 80.0 < previousProgressMeters) {
                continuityPenalty += 60.0;
            } else if (previousProgressMeters > 0.0
                    && maxForwardDeltaMeters > 0.0
                    && candidateProgress - previousProgressMeters > maxForwardDeltaMeters) {
                continuityPenalty += 40.0;
            }

            double headingPenalty = 0.0;
            if (hasReliableHeading) {
                double diff = GeometryUtils.angularDifferenceDegrees(heading, segBearing);
                if (diff > 110.0) {
                    headingPenalty = 180.0;
                } else if (diff > 70.0) {
                    headingPenalty = 60.0;
                }
            }

            double score = perpDist + continuityPenalty + headingPenalty;
            if (score < bestScore) {
                bestScore = score;
                bestPerpDist = perpDist;
                bestIdx = i;
                bestProgress = candidateProgress;
                bestSegBearing = segBearing;
            }
        }

        // Damp small backward GPS jitter (<80 m) when on-route and stationary or creeping
        if (bestPerpDist <= maxDeviationMeters
                && bestProgress < previousProgressMeters
                && (previousProgressMeters - bestProgress) < 80.0) {
            bestProgress = previousProgressMeters;
            bestIdx = Math.max(bestIdx, previousSegmentIndex);
        }

        boolean consistentOppositeHeading = hasReliableHeading
                && GeometryUtils.angularDifferenceDegrees(heading, bestSegBearing) > 110.0;

        RouteDeviationStatus deviationStatus;
        if (bestPerpDist > maxDeviationMeters) {
            deviationStatus = RouteDeviationStatus.OFF_ROUTE;
        } else if (allowReversingStatus
                && bestProgress + 150.0 < previousProgressMeters
                && consistentOppositeHeading) {
            deviationStatus = RouteDeviationStatus.REVERSING;
        } else if (bestPerpDist > 100.0) {
            deviationStatus = RouteDeviationStatus.SLIGHT_DEVIATION;
        } else {
            deviationStatus = RouteDeviationStatus.ON_ROUTE;
        }

        return new SegmentMatchResult(bestIdx, bestPerpDist, bestProgress, deviationStatus);
    }

    private boolean hasConfirmedReversingTrend(
            UUID tripId,
            double currentLat,
            double currentLon,
            Double heading,
            Double speed,
            List<RouteSegment> segments
    ) {
        if (heading == null || speed == null || speed <= 1.5 || segments == null || segments.isEmpty()) {
            return false;
        }
        List<LocationHistory> recent = locationHistoryRepository.findTop10ByTripIdOrderByRecordedAtDesc(tripId);
        if (recent.isEmpty()) {
            return false;
        }
        LocationHistory prev = recent.get(0);
        if (prev.getHeading() == null || prev.getSpeed() == null || prev.getSpeed() <= 1.5) {
            return false;
        }
        // Require previous ping heading to also align with reversing rather than a single jittery outlier
        double prevDiff = GeometryUtils.angularDifferenceDegrees(heading, prev.getHeading());
        double moved = GeometryUtils.haversineMeters(prev.getLocation().getY(), prev.getLocation().getX(), currentLat, currentLon);
        return prevDiff < 45.0 && moved > 20.0;
    }

    private TripLocationEvent rejectedEvent(UUID tripId, GpsLocationUpdateRequest req, String reason) {
        return TripLocationEvent.builder()
                .tripId(tripId)
                .lat(req.getLat())
                .lon(req.getLon())
                .sequenceNumber(req.getSequenceNumber())
                .trackingSessionId(req.getTrackingSessionId())
                .accepted(false)
                .rejectionReason(reason)
                .lastUpdatedAt(Instant.now())
                .build();
    }

    public record SegmentMatchResult(
            int segmentIndex,
            double distanceFromRouteMeters,
            double progressMeters,
            RouteDeviationStatus deviationStatus
    ) {}
}
