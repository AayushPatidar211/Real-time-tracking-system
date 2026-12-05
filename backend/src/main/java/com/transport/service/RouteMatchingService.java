package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.PassengerSearchRequest;
import com.transport.dto.response.AvailableBusResponse;
import com.transport.dto.response.EtaEstimateDto;
import com.transport.entity.*;
import com.transport.enums.*;
import com.transport.repository.*;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RouteMatchingService {

    private static final double PASSED_PICKUP_TOLERANCE_METERS = 120.0;
    private static final double MIN_JOURNEY_SEPARATION_METERS = 100.0;
    private static final double DIVIDED_HIGHWAY_SIDE_THRESHOLD_METERS = 35.0;

    private final TripRepository tripRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final RouteStopRepository routeStopRepository;
    private final ApprovedPickupPointRepository approvedPickupPointRepository;
    private final ApprovedPickupZoneRepository approvedPickupZoneRepository;
    private final EtaService etaService;
    private final AppProperties appProperties;
    private final TripEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<AvailableBusResponse> searchAvailableBuses(UUID passengerId, PassengerSearchRequest request) {
        eventPublisher.registerSearchWatcher(passengerId);

        double pickupLat = request.getPickup().getLat();
        double pickupLon = request.getPickup().getLon();
        double destLat = request.getDestination().getLat();
        double destLon = request.getDestination().getLon();

        double pickupRadius = appProperties.getTracking().getPickupMatchRadiusMeters();
        double destRadius = appProperties.getTracking().getDestinationMatchRadiusMeters();

        // Step 1: MySQL 8 spatial candidate filtering using R-tree SPATIAL INDEX (MBRIntersects) and ellipsoidal ST_Distance (meters)
        String pickupBboxWkt = GeometryUtils.buildBoundingBoxWkt(pickupLat, pickupLon, pickupRadius);
        String destBboxWkt = GeometryUtils.buildBoundingBoxWkt(destLat, destLon, destRadius);
        List<UUID> candidateIds = tripRepository.findCandidateActiveTripIds(
                pickupBboxWkt, destBboxWkt,
                pickupLat, pickupLon, pickupRadius,
                destLat, destLon, destRadius)
                .stream()
                .map(UUID::fromString)
                .toList();

        List<AvailableBusResponse> matches = new ArrayList<>();
        for (UUID tripId : candidateIds) {
            tripRepository.findByIdWithDetails(tripId).ifPresent(trip ->
                    evaluateTripMatch(trip, pickupLat, pickupLon, destLat, destLon, pickupRadius, destRadius)
                            .ifPresent(matches::add));
        }

        // Sort approaching buses by reliable ETA first, then remaining distance
        matches.sort(Comparator
                .comparing((AvailableBusResponse b) -> b.getEta() != null && b.getEta().isEtaAvailable() ? 0 : 1)
                .thenComparingInt(b -> b.getEta() != null && b.getEta().getEtaSeconds() != null
                        ? b.getEta().getEtaSeconds() : Integer.MAX_VALUE)
                .thenComparingDouble(AvailableBusResponse::getWalkingDistanceMeters));

        return matches;
    }

    /**
     * Evaluates whether a specific active trip matches a passenger's pickup & destination
     * respecting direction, ordered route progress, loops, self-intersections, and pickup policy.
     */
    public java.util.Optional<AvailableBusResponse> evaluateTripMatch(
            Trip trip,
            double pickupLat,
            double pickupLon,
            double destLat,
            double destLon,
            double pickupRadiusMeters,
            double destRadiusMeters
    ) {
        if (trip.getStatus() != TripStatus.ACTIVE
                || trip.getTrackingStatus() == TrackingStatus.UNAVAILABLE
                || trip.getLatestLocation() == null) {
            return java.util.Optional.empty();
        }

        if (trip.getRouteDeviationStatus() == RouteDeviationStatus.OFF_ROUTE
                || trip.getRouteDeviationStatus() == RouteDeviationStatus.REVERSING) {
            return java.util.Optional.empty();
        }

        Route route = trip.getRoute();
        List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId());
        if (segments.isEmpty()) {
            return java.util.Optional.empty();
        }
        List<RouteStop> stops = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId());
        List<ApprovedPickupPoint> approvedPoints =
                approvedPickupPointRepository.findByRouteIdOrderByRouteProgressMetersAsc(route.getId());
        List<ApprovedPickupZone> approvedZones = approvedPickupZoneRepository.findByRouteId(route.getId());

        double busProgress = trip.getRouteProgressMeters();

        // Step 2: Project pickup and destination onto ordered segments (finding all local minima for loops)
        List<SegmentProjection> pickupProjections = findLocalMinimumProjections(pickupLat, pickupLon, segments, pickupRadiusMeters);
        List<SegmentProjection> destProjections = findLocalMinimumProjections(destLat, destLon, segments, destRadiusMeters);

        if (pickupProjections.isEmpty() || destProjections.isEmpty()) {
            return java.util.Optional.empty();
        }

        // Step 3: Validate route direction: busProgress <= pickupProgress < destinationProgress
        OrderedPairMatch bestPair = findEarliestValidOrderedPair(busProgress, pickupProjections, destProjections);
        if (bestPair == null) {
            return java.util.Optional.empty();
        }

        // Step 4: Validate pickup & drop-off eligibility according to the route's PickupPolicy
        PickupEligibilityResult eligibility = evaluatePickupAndDropoffPolicy(
                route, stops, approvedPoints, approvedZones,
                pickupLat, pickupLon, destLat, destLon,
                busProgress, bestPair.pickup(), bestPair.destination(),
                pickupRadiusMeters, destRadiusMeters);

        if (!eligibility.eligible()) {
            return java.util.Optional.empty();
        }

        // Step 5: Compute road-based ETA
        EtaEstimateDto eta = etaService.calculateEta(
                trip, segments, stops,
                busProgress, eligibility.pickupProgressMeters(), eligibility.destinationProgressMeters());

        return java.util.Optional.of(AvailableBusResponse.builder()
                .tripId(trip.getId())
                .busId(trip.getBus().getId())
                .busName(trip.getBus().getBusName())
                .registrationNumber(trip.getBus().getRegistrationNumber())
                .routeId(route.getId())
                .routeName(route.getRouteName())
                .startName(route.getStartName())
                .destinationName(route.getDestinationName())
                .pickupPolicy(route.getPickupPolicy())
                .trackingStatus(trip.getTrackingStatus())
                .routeDeviationStatus(trip.getRouteDeviationStatus())
                .lastUpdatedAt(trip.getLastUpdatedAt())
                .currentLat(trip.getLatestLocation().getY())
                .currentLon(trip.getLatestLocation().getX())
                .currentSpeed(trip.getLatestSpeed())
                .busProgressMeters(busProgress)
                .pickupProgressMeters(eligibility.pickupProgressMeters())
                .destinationProgressMeters(eligibility.destinationProgressMeters())
                .routeMatchStatus("MATCHED")
                .pickupEligibilityStatus(eligibility.status())
                .eligiblePickupName(eligibility.pickupName())
                .eligiblePickupLat(eligibility.pickupLat())
                .eligiblePickupLon(eligibility.pickupLon())
                .walkingDistanceMeters(eligibility.walkingDistanceMeters())
                .pickupGuidance(eligibility.guidance())
                .driverAcknowledgementRequired(eligibility.driverAckRequired())
                .eta(eta)
                .build());
    }

    public List<SegmentProjection> findLocalMinimumProjections(
            double lat, double lon, List<RouteSegment> segments, double maxRadiusMeters
    ) {
        List<SegmentProjection> raw = new ArrayList<>();
        for (RouteSegment seg : segments) {
            Coordinate[] coords = seg.getSegmentGeometry().getCoordinates();
            double[] proj = GeometryUtils.projectPointOntoSegment(
                    lat, lon, coords[0].y, coords[0].x, coords[1].y, coords[1].x);
            if (proj[1] <= maxRadiusMeters) {
                double progress = seg.getCumulativeStartDistance() + proj[0] * seg.getDistanceMeters();
                raw.add(new SegmentProjection(seg.getSegmentOrder(), proj[1], progress, proj[3]));
            }
        }
        if (raw.isEmpty()) return List.of();

        // Group contiguous candidate segments into local minima (separating distinct visits in loops/intersections)
        List<SegmentProjection> minima = new ArrayList<>();
        SegmentProjection currentBest = raw.get(0);
        for (int i = 1; i < raw.size(); i++) {
            SegmentProjection next = raw.get(i);
            if (next.segmentIndex() - currentBest.segmentIndex() <= 5) {
                if (next.distanceMeters() < currentBest.distanceMeters()) {
                    currentBest = next;
                }
            } else {
                minima.add(currentBest);
                currentBest = next;
            }
        }
        minima.add(currentBest);
        return minima;
    }

    private OrderedPairMatch findEarliestValidOrderedPair(
            double busProgress,
            List<SegmentProjection> pickups,
            List<SegmentProjection> destinations
    ) {
        OrderedPairMatch best = null;
        for (SegmentProjection p : pickups) {
            if (p.progressMeters() + PASSED_PICKUP_TOLERANCE_METERS < busProgress) {
                continue;
            }
            for (SegmentProjection d : destinations) {
                if (d.progressMeters() >= p.progressMeters() + MIN_JOURNEY_SEPARATION_METERS) {
                    if (best == null || p.progressMeters() < best.pickup().progressMeters()) {
                        best = new OrderedPairMatch(p, d);
                    }
                    break;
                }
            }
        }
        return best;
    }

    private PickupEligibilityResult evaluatePickupAndDropoffPolicy(
            Route route,
            List<RouteStop> stops,
            List<ApprovedPickupPoint> approvedPoints,
            List<ApprovedPickupZone> approvedZones,
            double pickupLat, double pickupLon,
            double destLat, double destLon,
            double busProgress,
            SegmentProjection pickupProj,
            SegmentProjection destProj,
            double pickupRadiusMeters,
            double destRadiusMeters
    ) {
        PickupPolicy policy = route.getPickupPolicy();

        // Check Fixed Stops first when policy allows FIXED_STOPS or BOTH
        RouteStop bestPickupStop = null;
        double bestPickupStopDist = Double.MAX_VALUE;
        RouteStop bestDropoffStop = null;

        if (policy == PickupPolicy.FIXED_STOPS || policy == PickupPolicy.BOTH) {
            for (RouteStop stop : stops) {
                if (!stop.isPickupAllowed()) continue;
                if (stop.getRouteProgressMeters() + PASSED_PICKUP_TOLERANCE_METERS < busProgress) continue;
                double d = GeometryUtils.haversineMeters(pickupLat, pickupLon, stop.getLocation().getY(), stop.getLocation().getX());
                if (d <= pickupRadiusMeters && d < bestPickupStopDist) {
                    bestPickupStopDist = d;
                    bestPickupStop = stop;
                }
            }

            if (bestPickupStop != null) {
                double bestDropDist = Double.MAX_VALUE;
                for (RouteStop stop : stops) {
                    if (!stop.isDropoffAllowed()) continue;
                    if (stop.getRouteProgressMeters() <= bestPickupStop.getRouteProgressMeters() + MIN_JOURNEY_SEPARATION_METERS) continue;
                    double d = GeometryUtils.haversineMeters(destLat, destLon, stop.getLocation().getY(), stop.getLocation().getX());
                    if (d <= destRadiusMeters && d < bestDropDist) {
                        bestDropDist = d;
                        bestDropoffStop = stop;
                    }
                }
                // Also allow route final destination if within destRadiusMeters
                if (bestDropoffStop == null) {
                    double dEnd = GeometryUtils.haversineMeters(
                            destLat, destLon, route.getDestinationLocation().getY(), route.getDestinationLocation().getX());
                    if (dEnd <= destRadiusMeters && route.getDistanceMeters() > bestPickupStop.getRouteProgressMeters() + MIN_JOURNEY_SEPARATION_METERS) {
                        return new PickupEligibilityResult(
                                true,
                                "ELIGIBLE",
                                bestPickupStop.getStopName(),
                                bestPickupStop.getLocation().getY(),
                                bestPickupStop.getLocation().getX(),
                                bestPickupStopDist,
                                bestPickupStop.getRouteProgressMeters(),
                                route.getDistanceMeters(),
                                bestPickupStopDist > 80
                                        ? "Board at fixed stop \"" + bestPickupStop.getStopName() + "\" (~" + Math.round(bestPickupStopDist) + " m walk)."
                                        : "Board at fixed stop \"" + bestPickupStop.getStopName() + "\".",
                                false
                        );
                    }
                } else {
                    return new PickupEligibilityResult(
                            true,
                            "ELIGIBLE",
                            bestPickupStop.getStopName(),
                            bestPickupStop.getLocation().getY(),
                            bestPickupStop.getLocation().getX(),
                            bestPickupStopDist,
                            bestPickupStop.getRouteProgressMeters(),
                            bestDropoffStop.getRouteProgressMeters(),
                            bestPickupStopDist > 80
                                    ? "Board at \"" + bestPickupStop.getStopName() + "\" (~" + Math.round(bestPickupStopDist) + " m walk) to \"" + bestDropoffStop.getStopName() + "\"."
                                    : "Board at \"" + bestPickupStop.getStopName() + "\" to \"" + bestDropoffStop.getStopName() + "\".",
                            false
                    );
                }
            }

            if (policy == PickupPolicy.FIXED_STOPS) {
                return PickupEligibilityResult.ineligible();
            }
        }

        // FLEXIBLE_PICKUP or BOTH fallback: check driver-approved pickup points and permitted zones
        ApprovedPickupPoint bestApprovedPoint = null;
        double bestPointDist = Double.MAX_VALUE;
        for (ApprovedPickupPoint point : approvedPoints) {
            if (!point.isPickupAllowed() || point.getApprovalStatus() == ApprovalStatus.RESTRICTED) continue;
            if (point.getRouteProgressMeters() + PASSED_PICKUP_TOLERANCE_METERS < busProgress) continue;
            double d = GeometryUtils.haversineMeters(pickupLat, pickupLon, point.getLocation().getY(), point.getLocation().getX());
            if (d <= pickupRadiusMeters && d < bestPointDist) {
                bestPointDist = d;
                bestApprovedPoint = point;
            }
        }

        Point pickupJts = GeometryUtils.createPoint(pickupLat, pickupLon);
        boolean insideApprovedZone = approvedZones.stream()
                .anyMatch(z -> z.getApprovalStatus() == ApprovalStatus.APPROVED && z.getZoneGeometry().contains(pickupJts));

        if (bestApprovedPoint != null) {
            boolean needsConfirmation = bestApprovedPoint.getApprovalStatus() == ApprovalStatus.REQUIRES_CONFIRMATION
                    || bestPointDist > DIVIDED_HIGHWAY_SIDE_THRESHOLD_METERS
                    || pickupProj.distanceMeters() > DIVIDED_HIGHWAY_SIDE_THRESHOLD_METERS;
            String status = needsConfirmation ? "CONFIRMATION_REQUIRED" : "ELIGIBLE";
            String guidance = needsConfirmation
                    ? "Walk ~" + Math.round(bestPointDist) + " m to \"" + bestApprovedPoint.getLocationName()
                    + "\" on the correct travel side of the road. Send a pickup request for driver confirmation."
                    : "Eligible roadside pickup at \"" + bestApprovedPoint.getLocationName() + "\".";
            return new PickupEligibilityResult(
                    true,
                    status,
                    bestApprovedPoint.getLocationName(),
                    bestApprovedPoint.getLocation().getY(),
                    bestApprovedPoint.getLocation().getX(),
                    bestPointDist,
                    bestApprovedPoint.getRouteProgressMeters(),
                    destProj.progressMeters(),
                    guidance,
                    needsConfirmation
            );
        }

        if (insideApprovedZone && pickupProj.distanceMeters() <= pickupRadiusMeters) {
            boolean confirmationNeeded = pickupProj.distanceMeters() > DIVIDED_HIGHWAY_SIDE_THRESHOLD_METERS;
            return new PickupEligibilityResult(
                    true,
                    confirmationNeeded ? "CONFIRMATION_REQUIRED" : "ELIGIBLE",
                    "Approved Pickup Zone",
                    pickupLat,
                    pickupLon,
                    pickupProj.distanceMeters(),
                    pickupProj.progressMeters(),
                    destProj.progressMeters(),
                    "Inside permitted roadside pickup zone. Wait on the travel-direction side and send a pickup request.",
                    confirmationNeeded
            );
        }

        // If near the route without an explicit approved point, never guarantee unsafe highway boarding:
        // only allow with explicit CONFIRMATION_REQUIRED if very close (< 250m) to route corridor
        if (pickupProj.distanceMeters() <= 250.0) {
            return new PickupEligibilityResult(
                    true,
                    "CONFIRMATION_REQUIRED",
                    "Roadside Pickup (Confirmation Required)",
                    pickupLat,
                    pickupLon,
                    pickupProj.distanceMeters(),
                    pickupProj.progressMeters(),
                    destProj.progressMeters(),
                    "Roadside safety data is limited here (e.g., divided highway or no designated bay). Driver confirmation is required.",
                    true
            );
        }

        return PickupEligibilityResult.ineligible();
    }

    public record SegmentProjection(int segmentIndex, double distanceMeters, double progressMeters, double bearingDegrees) {}

    private record OrderedPairMatch(SegmentProjection pickup, SegmentProjection destination) {}

    private record PickupEligibilityResult(
            boolean eligible,
            String status,
            String pickupName,
            double pickupLat,
            double pickupLon,
            double walkingDistanceMeters,
            double pickupProgressMeters,
            double destinationProgressMeters,
            String guidance,
            boolean driverAckRequired
    ) {
        static PickupEligibilityResult ineligible() {
            return new PickupEligibilityResult(false, "INELIGIBLE", null, 0, 0, 0, 0, 0, null, false);
        }
    }
}
