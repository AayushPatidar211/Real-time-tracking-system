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

    public PassengerTrackingResponse buildTrackingResponse(
            PassengerTrackingHistory record,
            String explicitGuidance,
            boolean eligibleToTrack
    ) {
        Trip trip = tripRepository.findByIdWithDetails(record.getTrip().getId()).orElse(record.getTrip());
        Route route = trip.getRoute();
        List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId());
        List<RouteStop> stops = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId());
        List<ApprovedPickupPoint> approvedPoints =
                approvedPickupPointRepository.findByRouteIdOrderByRouteProgressMetersAsc(route.getId());

        double pickupLat = record.getPickupLocation().getY();
        double pickupLon = record.getPickupLocation().getX();
        double destLat = record.getDestinationLocation().getY();
        double destLon = record.getDestinationLocation().getX();

        double pickupProgress = projectPointProgress(pickupLat, pickupLon, segments, 0);
        double destProgress = projectPointProgress(destLat, destLon, segments, 0);
        if (destProgress <= pickupProgress) {
            destProgress = route.getDistanceMeters();
        }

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
                .trackingId(record.getId())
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
                .trackingLifecycleStatus(record.getStatus())
                .tripStatus(trip.getStatus())
                .gpsTrackingStatus(trip.getTrackingStatus())
                .routeDeviationStatus(trip.getRouteDeviationStatus())
                .interruptionReason(trip.getInterruptionReason())
                .pickupName(record.getPickupName())
                .pickupLat(pickupLat)
                .pickupLon(pickupLon)
                .passengerDestinationName(record.getDestinationName())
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
                .trackingStartedAt(record.getTrackingStartedAt())
                .trackingEndedAt(record.getTrackingEndedAt())
                .eta(eta)
                .pickupGuidance(explicitGuidance)
                .eligibleToTrack(eligibleToTrack)
                .routeCoordinates(GeometryUtils.extractOrderedLineCoordinates(trip.getConfirmedRouteSnapshot()))
                .stops(stopDtos)
                .approvedPickupPoints(pickupDtos)
                .build();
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
