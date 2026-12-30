package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.StartPassengerTrackingRequest;
import com.transport.dto.response.*;
import com.transport.entity.*;
import com.transport.enums.PassengerTrackingStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.exception.BadRequestException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.*;
import com.transport.util.GeometryUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingService {

    private final TrackingHistoryRepository trackingHistoryRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final RouteStopRepository routeStopRepository;
    private final ApprovedPickupPointRepository approvedPickupPointRepository;
    private final RouteMatchingService routeMatchingService;
    private final EtaService etaService;
    private final AppProperties appProperties;

    @Transactional
    public PassengerTrackingResponse startTracking(UUID passengerId, StartPassengerTrackingRequest request) {
        User passenger = userRepository.findById(passengerId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger account not found"));

        Trip trip = tripRepository.findByIdWithDetails(request.getTripId())
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));

        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("This bus trip has already ended.", "TRIP_NOT_ACTIVE");
        }
        if (trip.getTrackingStatus() == TrackingStatus.UNAVAILABLE) {
            throw new BadRequestException("Live GPS tracking for this bus is currently unavailable.", "TRACKING_UNAVAILABLE");
        }

        // Revalidate eligibility before opening live tracking
        double pickupRadius = appProperties.getTracking().getPickupMatchRadiusMeters();
        double destRadius = appProperties.getTracking().getDestinationMatchRadiusMeters();
        AvailableBusResponse eligibility = routeMatchingService.evaluateTripMatch(
                        trip,
                        request.getPickup().getLat(),
                        request.getPickup().getLon(),
                        request.getDestination().getLat(),
                        request.getDestination().getLon(),
                        pickupRadius,
                        destRadius)
                .orElseThrow(() -> new BadRequestException(
                        "This bus is no longer eligible for your selected pickup and destination.",
                        "TRIP_NOT_ELIGIBLE"));

        // Prevent duplicate active tracking records on repeated clicks or page refreshes
        Optional<PassengerTrackingHistory> existing = trackingHistoryRepository
                .findByPassengerIdAndTripIdAndStatus(passengerId, trip.getId(), PassengerTrackingStatus.TRACKING);
        if (existing.isPresent()) {
            return buildTrackingResponse(existing.get(), eligibility.getPickupGuidance(), true);
        }

        String pickupName = (request.getPickup().getName() != null && !request.getPickup().getName().isBlank())
                ? request.getPickup().getName().trim()
                : eligibility.getEligiblePickupName();
        String destName = (request.getDestination().getName() != null && !request.getDestination().getName().isBlank())
                ? request.getDestination().getName().trim()
                : trip.getRoute().getDestinationName();

        PassengerTrackingHistory record = PassengerTrackingHistory.builder()
                .passenger(passenger)
                .trip(trip)
                .bus(trip.getBus())
                .pickupLocation(GeometryUtils.createPoint(request.getPickup().getLat(), request.getPickup().getLon()))
                .pickupName(pickupName)
                .destinationLocation(GeometryUtils.createPoint(request.getDestination().getLat(), request.getDestination().getLon()))
                .destinationName(destName)
                .trackingStartedAt(Instant.now())
                .status(PassengerTrackingStatus.TRACKING)
                .build();
        record = trackingHistoryRepository.saveAndFlush(record);

        return buildTrackingResponse(record, eligibility.getPickupGuidance(), true);
    }

    @Transactional(readOnly = true)
    public List<PassengerTrackingResponse> getActiveTracking(UUID passengerId) {
        return trackingHistoryRepository.findActiveByPassengerId(passengerId).stream()
                .map(record -> buildTrackingResponse(record, null, record.getTrip().getStatus() == TripStatus.ACTIVE))
                .toList();
    }

    @Transactional
    public PassengerTrackingResponse stopTracking(UUID passengerId, UUID trackingId) {
        PassengerTrackingHistory record = trackingHistoryRepository.findByIdAndPassengerId(trackingId, passengerId)
                .orElseThrow(() -> new ResourceNotFoundException("Tracking session not found", "TRACKING_NOT_FOUND"));
        if (record.getStatus() == PassengerTrackingStatus.TRACKING) {
            record.setStatus(PassengerTrackingStatus.STOPPED);
            record.setTrackingEndedAt(Instant.now());
            record = trackingHistoryRepository.save(record);
        }
        return buildTrackingResponse(record, null, false);
    }

    @Transactional(readOnly = true)
    public PassengerTrackingResponse getTrackingDetail(UUID passengerId, UUID trackingId) {
        PassengerTrackingHistory record = trackingHistoryRepository.findByIdAndPassengerId(trackingId, passengerId)
                .orElseThrow(() -> new ResourceNotFoundException("Tracking record not found", "TRACKING_NOT_FOUND"));
        boolean eligible = record.getTrip().getStatus() == TripStatus.ACTIVE
                && record.getTrip().getTrackingStatus() != TrackingStatus.UNAVAILABLE;
        return buildTrackingResponse(record, null, eligible);
    }

    @Transactional(readOnly = true)
    public PassengerTrackingResponse getPublicLiveTrackingSnapshot(StartPassengerTrackingRequest request) {
        Trip trip = tripRepository.findByIdWithDetails(request.getTripId())
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));

        return buildPublicSnapshotResponse(
                trip,
                request.getPickup().getLat(),
                request.getPickup().getLon(),
                request.getPickup().getName(),
                request.getDestination().getLat(),
                request.getDestination().getLon(),
                request.getDestination().getName());
    }

    @Transactional(readOnly = true)
    public PassengerTrackingResponse getPublicTripSnapshot(
            UUID tripId,
            Double pickupLat,
            Double pickupLon,
            String pickupName,
            Double destLat,
            Double destLon,
            String destinationName
    ) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));
        Route route = trip.getRoute();

        double resolvedPickupLat;
        double resolvedPickupLon;
        if (pickupLat != null || pickupLon != null) {
            validateQueryCoords(pickupLat, pickupLon, "pickup");
            resolvedPickupLat = pickupLat;
            resolvedPickupLon = pickupLon;
        } else {
            resolvedPickupLat = route.getStartLocation().getY();
            resolvedPickupLon = route.getStartLocation().getX();
        }

        double resolvedDestLat;
        double resolvedDestLon;
        if (destLat != null || destLon != null) {
            validateQueryCoords(destLat, destLon, "destination");
            resolvedDestLat = destLat;
            resolvedDestLon = destLon;
        } else {
            resolvedDestLat = route.getDestinationLocation().getY();
            resolvedDestLon = route.getDestinationLocation().getX();
        }

        return buildPublicSnapshotResponse(
                trip,
                resolvedPickupLat,
                resolvedPickupLon,
                pickupName != null && !pickupName.isBlank() ? pickupName : route.getStartName(),
                resolvedDestLat,
                resolvedDestLon,
                destinationName != null && !destinationName.isBlank() ? destinationName : route.getDestinationName());
    }

    private PassengerTrackingResponse buildPublicSnapshotResponse(
            Trip trip,
            double pickupLat,
            double pickupLon,
            String requestedPickupName,
            double destLat,
            double destLon,
            String requestedDestName
    ) {
        Route route = trip.getRoute();
        String guidance = null;
        boolean eligibleToTrack = false;
        String resolvedPickupName = (requestedPickupName != null && !requestedPickupName.isBlank())
                ? requestedPickupName.trim()
                : route.getStartName();

        if (trip.getStatus() == TripStatus.ACTIVE && trip.getTrackingStatus() != TrackingStatus.UNAVAILABLE) {
            double pickupRadius = appProperties.getTracking().getPickupMatchRadiusMeters();
            double destRadius = appProperties.getTracking().getDestinationMatchRadiusMeters();
            Optional<AvailableBusResponse> match = routeMatchingService.evaluateTripMatch(
                    trip, pickupLat, pickupLon, destLat, destLon, pickupRadius, destRadius);
            if (match.isPresent()) {
                eligibleToTrack = true;
                guidance = match.get().getPickupGuidance();
                if (requestedPickupName == null || requestedPickupName.isBlank()) {
                    resolvedPickupName = match.get().getEligiblePickupName();
                }
            }
        }

        String resolvedDestName = (requestedDestName != null && !requestedDestName.isBlank())
                ? requestedDestName.trim()
                : route.getDestinationName();

        PassengerTrackingStatus lifecycleStatus = trip.getStatus() == TripStatus.ACTIVE
                ? PassengerTrackingStatus.TRACKING
                : PassengerTrackingStatus.BUS_TRIP_ENDED;

        return buildTrackingResponse(
                null,
                trip,
                pickupLat,
                pickupLon,
                resolvedPickupName,
                destLat,
                destLon,
                resolvedDestName,
                lifecycleStatus,
                trip.getStartedAt(),
                trip.getEndedAt(),
                guidance,
                eligibleToTrack);
    }

    private void validateQueryCoords(Double lat, Double lon, String label) {
        if (lat == null || lon == null
                || !Double.isFinite(lat) || !Double.isFinite(lon)
                || lat < -90.0 || lat > 90.0
                || lon < -180.0 || lon > 180.0) {
            throw new BadRequestException("Invalid " + label + " coordinates provided.", "INVALID_COORDINATES");
        }
    }

    public PassengerTrackingResponse buildTrackingResponse(
            PassengerTrackingHistory record,
            String explicitGuidance,
            boolean eligibleToTrack
    ) {
        Trip trip = tripRepository.findByIdWithDetails(record.getTrip().getId()).orElse(record.getTrip());
        return buildTrackingResponse(
                record.getId(),
                trip,
                record.getPickupLocation().getY(),
                record.getPickupLocation().getX(),
                record.getPickupName(),
                record.getDestinationLocation().getY(),
                record.getDestinationLocation().getX(),
                record.getDestinationName(),
                record.getStatus(),
                record.getTrackingStartedAt(),
                record.getTrackingEndedAt(),
                explicitGuidance,
                eligibleToTrack);
    }

    private PassengerTrackingResponse buildTrackingResponse(
            UUID trackingId,
            Trip trip,
            double pickupLat,
            double pickupLon,
            String pickupName,
            double destLat,
            double destLon,
            String passengerDestinationName,
            PassengerTrackingStatus lifecycleStatus,
            Instant trackingStartedAt,
            Instant trackingEndedAt,
            String explicitGuidance,
            boolean eligibleToTrack
    ) {
        Route route = trip.getRoute();
        List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId());
        List<RouteStop> stops = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId());
        List<ApprovedPickupPoint> approvedPoints =
                approvedPickupPointRepository.findByRouteIdOrderByRouteProgressMetersAsc(route.getId());

        double[] orderedProgress = resolveOrderedProgress(
                pickupLat, pickupLon, destLat, destLon, segments, trip.getRouteProgressMeters(), route.getDistanceMeters());
        double pickupProgress = orderedProgress[0];
        double destProgress = orderedProgress[1];

        EtaEstimateDto eta = etaService.calculateEta(
                trip, segments, stops, trip.getRouteProgressMeters(), pickupProgress, destProgress);

        List<RouteStopDto> stopDtos = stops.stream()
                .map(s -> RouteStopDto.builder()
                        .id(s.getId())
                        .stopName(s.getStopName())
                        .lat(s.getLocation().getY())
                        .lon(s.getLocation().getX())
                        .stopOrder(s.getStopOrder())
                        .routeProgressMeters(s.getRouteProgressMeters())
                        .pickupAllowed(s.isPickupAllowed())
                        .dropoffAllowed(s.isDropoffAllowed())
                        .estimatedStopDurationSeconds(s.getEstimatedStopDurationSeconds())
                        .build())
                .toList();

        List<ApprovedPickupPointDto> pickupDtos = approvedPoints.stream()
                .map(p -> ApprovedPickupPointDto.builder()
                        .id(p.getId())
                        .locationName(p.getLocationName())
                        .lat(p.getLocation().getY())
                        .lon(p.getLocation().getX())
                        .routeProgressMeters(p.getRouteProgressMeters())
                        .pickupAllowed(p.isPickupAllowed())
                        .dropoffAllowed(p.isDropoffAllowed())
                        .approvalStatus(p.getApprovalStatus())
                        .build())
                .toList();

        return PassengerTrackingResponse.builder()
                .trackingId(trackingId)
                .tripId(trip.getId())
                .busId(trip.getBus().getId())
                .busName(trip.getBus().getBusName())
                .registrationNumber(trip.getBus().getRegistrationNumber())
                .routeId(route.getId())
                .routeName(route.getRouteName())
                .startName(route.getStartName())
                .destinationName(route.getDestinationName())
                .pickupPolicy(route.getPickupPolicy())
                .routeVersion(trip.getRouteVersion())
                .trackingLifecycleStatus(lifecycleStatus)
                .tripStatus(trip.getStatus())
                .gpsTrackingStatus(trip.getTrackingStatus())
                .routeDeviationStatus(trip.getRouteDeviationStatus())
                .interruptionReason(trip.getInterruptionReason())
                .pickupName(pickupName)
                .pickupLat(pickupLat)
                .pickupLon(pickupLon)
                .passengerDestinationName(passengerDestinationName)
                .passengerDestinationLat(destLat)
                .passengerDestinationLon(destLon)
                .busLat(trip.getLatestLocation() != null ? trip.getLatestLocation().getY() : null)
                .busLon(trip.getLatestLocation() != null ? trip.getLatestLocation().getX() : null)
                .busSpeed(trip.getLatestSpeed())
                .busHeading(trip.getLatestHeading())
                .busAccuracy(trip.getLatestAccuracy())
                .lastUpdatedAt(trip.getLastUpdatedAt())
                .busProgressMeters(trip.getRouteProgressMeters())
                .pickupProgressMeters(pickupProgress)
                .destinationProgressMeters(destProgress)
                .trackingStartedAt(trackingStartedAt)
                .trackingEndedAt(trackingEndedAt)
                .eta(eta)
                .pickupGuidance(explicitGuidance)
                .eligibleToTrack(eligibleToTrack)
                .routeCoordinates(GeometryUtils.extractOrderedLineCoordinates(trip.getConfirmedRouteSnapshot()))
                .stops(stopDtos)
                .approvedPickupPoints(pickupDtos)
                .build();
    }

    private double[] resolveOrderedProgress(
            double pickupLat,
            double pickupLon,
            double destLat,
            double destLon,
            List<RouteSegment> segments,
            double busProgress,
            double routeTotalDistance
    ) {
        if (segments.isEmpty()) {
            return new double[]{0.0, routeTotalDistance};
        }
        double searchRadius = Math.max(appProperties.getTracking().getPickupMatchRadiusMeters(), 2500.0);
        List<RouteMatchingService.SegmentProjection> pickupMinima =
                routeMatchingService.findLocalMinimumProjections(pickupLat, pickupLon, segments, searchRadius);
        List<RouteMatchingService.SegmentProjection> destMinima =
                routeMatchingService.findLocalMinimumProjections(destLat, destLon, segments, searchRadius);

        if (!pickupMinima.isEmpty() && !destMinima.isEmpty()) {
            // Prefer earliest pair not yet passed by bus
            for (var p : pickupMinima) {
                if (p.progressMeters() + 120.0 < busProgress) {
                    continue;
                }
                for (var d : destMinima) {
                    if (d.progressMeters() >= p.progressMeters() + 100.0) {
                        return new double[]{p.progressMeters(), d.progressMeters()};
                    }
                }
            }
            // Fallback to nearest valid ordered pair if bus already passed pickup
            double bestCost = Double.MAX_VALUE;
            double[] fallbackPair = null;
            for (var p : pickupMinima) {
                for (var d : destMinima) {
                    if (d.progressMeters() >= p.progressMeters() + 100.0) {
                        double cost = p.distanceMeters() + d.distanceMeters();
                        if (cost < bestCost) {
                            bestCost = cost;
                            fallbackPair = new double[]{p.progressMeters(), d.progressMeters()};
                        }
                    }
                }
            }
            if (fallbackPair != null) {
                return fallbackPair;
            }
        }

        double pickupProgress = projectPointProgress(pickupLat, pickupLon, segments, 0);
        double destProgress = projectPointProgress(destLat, destLon, segments, 0);
        if (destProgress <= pickupProgress) {
            destProgress = routeTotalDistance;
        }
        return new double[]{pickupProgress, destProgress};
    }

    private double projectPointProgress(double lat, double lon, List<RouteSegment> segments, int startIndex) {
        if (segments.isEmpty()) return 0.0;
        double bestDist = Double.MAX_VALUE;
        double bestProgress = 0.0;
        for (int i = startIndex; i < segments.size(); i++) {
            RouteSegment seg = segments.get(i);
            var coords = seg.getSegmentGeometry().getCoordinates();
            double[] proj = GeometryUtils.projectPointOntoSegment(
                    lat, lon, coords[0].y, coords[0].x, coords[1].y, coords[1].x);
            if (proj[1] < bestDist) {
                bestDist = proj[1];
                bestProgress = seg.getCumulativeStartDistance() + proj[0] * seg.getDistanceMeters();
            }
        }
        return bestProgress;
    }
}
