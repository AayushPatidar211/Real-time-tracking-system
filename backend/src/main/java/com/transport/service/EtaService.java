package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.config.CacheConfig;
import com.transport.dto.response.EtaEstimateDto;
import com.transport.entity.LocationHistory;
import com.transport.entity.RouteSegment;
import com.transport.entity.RouteStop;
import com.transport.entity.Trip;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.repository.LocationHistoryRepository;
import com.transport.util.GeometryUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class EtaService {

    private final LocationHistoryRepository locationHistoryRepository;
    private final AppProperties appProperties;

    @Cacheable(
            value = CacheConfig.CACHE_ETA,
            key = "#trip.id + ':' + #trip.routeVersion + ':' + T(java.lang.Math).round(#busProgressMeters / 50.0) + ':' + T(java.lang.Math).round(#pickupProgressMeters / 50.0) + ':' + T(java.lang.Math).round(#destinationProgressMeters / 50.0) + ':' + #trip.trackingStatus + ':' + #trip.routeDeviationStatus + ':' + (#trip.latestSpeed != null ? T(java.lang.Math).round(#trip.latestSpeed / 2.0) : 'na') + ':' + #root.target.isAccuracyValid(#trip)"
    )
    public EtaEstimateDto calculateEta(
            Trip trip,
            List<RouteSegment> segments,
            List<RouteStop> stops,
            double busProgressMeters,
            double pickupProgressMeters,
            double destinationProgressMeters
    ) {
        double remainingToPickup = Math.max(0.0, pickupProgressMeters - busProgressMeters);
        double remainingToDest = Math.max(0.0, destinationProgressMeters - busProgressMeters);

        if (trip.getStatus() != TripStatus.ACTIVE) {
            return unavailable("Bus trip is no longer active", remainingToPickup, remainingToDest);
        }

        if (trip.getTrackingStatus() == TrackingStatus.UNAVAILABLE || trip.getLatestLocation() == null) {
            return unavailable("Live GPS tracking is currently unavailable", remainingToPickup, remainingToDest);
        }

        if (trip.getLatestAccuracy() != null
                && trip.getLatestAccuracy() > appProperties.getTracking().getMaxAccuracyMeters()) {
            return unavailable("GPS accuracy is too low to estimate arrival time", remainingToPickup, remainingToDest);
        }

        if (trip.getRouteDeviationStatus() == RouteDeviationStatus.OFF_ROUTE
                || trip.getRouteDeviationStatus() == RouteDeviationStatus.REVERSING) {
            return unavailable("Bus has deviated from its confirmed route", remainingToPickup, remainingToDest);
        }

        if (busProgressMeters > pickupProgressMeters + 120.0) {
            return unavailable("Bus appears to have already passed this pickup point", 0.0, remainingToDest);
        }

        // Calculate actual road distance & baseline road duration across ordered segments
        RoadSlice toPickup = sumRoadSlice(segments, busProgressMeters, pickupProgressMeters);
        RoadSlice toDestination = sumRoadSlice(segments, busProgressMeters, destinationProgressMeters);

        double plannedStopDelayToPickup = sumPlannedStopDelays(stops, busProgressMeters, pickupProgressMeters);
        double plannedStopDelayToDest = sumPlannedStopDelays(stops, busProgressMeters, destinationProgressMeters);

        boolean stationary = isBusStationary(trip);
        boolean delayed = trip.getTrackingStatus() == TrackingStatus.DELAYED;
        boolean slightDeviation = trip.getRouteDeviationStatus() == RouteDeviationStatus.SLIGHT_DEVIATION;

        double adjustedPickupSeconds = adjustWithObservedSpeed(
                toPickup.distanceMeters(), toPickup.durationSeconds(), trip.getLatestSpeed(), stationary)
                + plannedStopDelayToPickup;
        double adjustedDestSeconds = adjustWithObservedSpeed(
                toDestination.distanceMeters(), toDestination.durationSeconds(), trip.getLatestSpeed(), stationary)
                + plannedStopDelayToDest;

        // Avoid displaying 0 if still approaching (> 50m away)
        int etaSec = (int) Math.max(remainingToPickup < 50 ? 0 : 60, Math.round(adjustedPickupSeconds));
        int destSec = (int) Math.max(etaSec, Math.round(adjustedDestSeconds));

        int centerMin = Math.max(1, (int) Math.round(etaSec / 60.0));
        if (remainingToPickup < 50) {
            centerMin = 0;
        }
        int destMin = Math.max(centerMin, (int) Math.round(destSec / 60.0));

        boolean uncertain = delayed || slightDeviation || stationary;
        int spread = uncertain ? Math.max(2, (int) Math.ceil(centerMin * 0.25)) : Math.max(1, (int) Math.ceil(centerMin * 0.12));
        int minMin = Math.max(0, centerMin - (centerMin > 2 ? 1 : 0));
        int maxMin = centerMin + spread;

        String display;
        String reason = null;
        if (delayed) {
            display = "Delayed (~" + minMin + "–" + maxMin + " mins, uncertain)";
            reason = "GPS updates delayed; showing estimate from last known location";
        } else if (stationary) {
            display = "Approximately " + minMin + "–" + maxMin + " mins (bus stopped)";
            reason = "Bus is currently stationary";
        } else if (centerMin == 0) {
            display = "Arriving now";
        } else if (minMin == maxMin) {
            display = "Approximately " + centerMin + " min" + (centerMin == 1 ? "" : "s");
        } else {
            display = "Approximately " + minMin + "–" + maxMin + " mins";
        }

        return EtaEstimateDto.builder()
                .etaAvailable(true)
                .uncertain(uncertain)
                .stationary(stationary)
                .etaMinMinutes(minMin)
                .etaMaxMinutes(maxMin)
                .etaSeconds(etaSec)
                .destinationEtaMinutes(destMin)
                .remainingRoadDistanceMeters(toPickup.distanceMeters())
                .remainingToDestinationMeters(toDestination.distanceMeters())
                .displayText(display)
                .reason(reason)
                .build();
    }

    private RoadSlice sumRoadSlice(List<RouteSegment> segments, double startMeters, double endMeters) {
        if (endMeters <= startMeters || segments == null || segments.isEmpty()) {
            return new RoadSlice(0.0, 0.0);
        }
        double distSum = 0.0;
        double durSum = 0.0;
        for (RouteSegment seg : segments) {
            double segStart = seg.getCumulativeStartDistance();
            double segEnd = seg.getCumulativeEndDistance();
            if (segEnd <= startMeters || segStart >= endMeters) {
                continue;
            }
            double overlapStart = Math.max(segStart, startMeters);
            double overlapEnd = Math.min(segEnd, endMeters);
            double segLen = Math.max(seg.getDistanceMeters(), 0.01);
            double fraction = Math.max(0.0, Math.min(1.0, (overlapEnd - overlapStart) / segLen));
            distSum += segLen * fraction;
            durSum += seg.getEstimatedDurationSeconds() * fraction;
        }
        return new RoadSlice(distSum, durSum);
    }

    private double sumPlannedStopDelays(List<RouteStop> stops, double startMeters, double endMeters) {
        if (stops == null || stops.isEmpty()) return 0.0;
        double total = 0.0;
        for (RouteStop stop : stops) {
            if (stop.getRouteProgressMeters() > startMeters + 30.0
                    && stop.getRouteProgressMeters() < endMeters - 30.0) {
                total += stop.getEstimatedStopDurationSeconds();
            }
        }
        return total;
    }

    private double adjustWithObservedSpeed(
            double remainingDistanceMeters,
            double baselineDurationSeconds,
            Double latestSpeedMps,
            boolean stationary
    ) {
        if (remainingDistanceMeters <= 0.0) return 0.0;
        if (stationary || latestSpeedMps == null || latestSpeedMps < 1.0) {
            // Do not divide by zero! Use baseline road speed + stationary buffer when stopped
            double base = baselineDurationSeconds > 0
                    ? baselineDurationSeconds
                    : remainingDistanceMeters / appProperties.getEta().getDefaultFallbackSpeedMps();
            return stationary ? base + 90.0 : base;
        }
        // Clamp observed speed to realistic public bus operating speed (3 m/s to 25 m/s)
        double clampedSpeed = Math.max(3.0, Math.min(25.0, latestSpeedMps));
        double observedDuration = remainingDistanceMeters / clampedSpeed;
        if (baselineDurationSeconds <= 0) {
            return observedDuration;
        }
        // Blend 65% road-profile duration + 35% observed live speed duration
        return 0.65 * baselineDurationSeconds + 0.35 * observedDuration;
    }

    public boolean isAccuracyValid(Trip trip) {
        return trip == null
                || trip.getLatestAccuracy() == null
                || trip.getLatestAccuracy() <= appProperties.getTracking().getMaxAccuracyMeters();
    }

    private boolean isBusStationary(Trip trip) {
        List<LocationHistory> recent = locationHistoryRepository.findTop10ByTripIdOrderByRecordedAtDesc(trip.getId());
        if (recent.size() < 2) {
            return false;
        }
        LocationHistory newest = recent.get(0);
        LocationHistory older = recent.get(Math.min(2, recent.size() - 1));
        double movedMeters = GeometryUtils.haversineMeters(
                newest.getLocation().getY(), newest.getLocation().getX(),
                older.getLocation().getY(), older.getLocation().getX());
        if (movedMeters > 15.0) {
            return false;
        }
        int lowSpeedSamples = 0;
        int inspected = Math.min(3, recent.size());
        for (int i = 0; i < inspected; i++) {
            Double spd = recent.get(i).getSpeed();
            if (spd != null && spd < 0.5) {
                lowSpeedSamples++;
            }
        }
        return lowSpeedSamples >= 2 || (recent.size() >= 3 && movedMeters < 15.0);
    }

    private EtaEstimateDto unavailable(String reason, double remainingToPickup, double remainingToDest) {
        return EtaEstimateDto.builder()
                .etaAvailable(false)
                .uncertain(true)
                .stationary(false)
                .remainingRoadDistanceMeters(remainingToPickup)
                .remainingToDestinationMeters(remainingToDest)
                .displayText("ETA unavailable")
                .reason(reason)
                .build();
    }

    private record RoadSlice(double distanceMeters, double durationSeconds) {}
}
