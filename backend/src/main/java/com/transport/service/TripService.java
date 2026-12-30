package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.InterruptTripRequest;
import com.transport.dto.request.RouteSaveRequest;
import com.transport.dto.request.StartTripRequest;
import com.transport.dto.response.*;
import com.transport.entity.*;
import com.transport.enums.*;
import com.transport.exception.BadRequestException;
import com.transport.exception.ConflictException;
import com.transport.exception.ForbiddenException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.*;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TripService {

    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final ApprovedPickupPointRepository approvedPickupPointRepository;
    private final TrackingHistoryRepository trackingHistoryRepository;
    private final PickupRequestRepository pickupRequestRepository;
    private final UserRepository userRepository;
    private final RouteService routeService;
    private final LocationService locationService;
    private final TripEventPublisher eventPublisher;
    private final AppProperties appProperties;

    @Transactional
    public TripResponse startTrip(UUID driverId, StartTripRequest request) {
        User driver = userRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver account not found"));

        if (driver.getRole() != UserRole.DRIVER) {
            throw new ForbiddenException("Only drivers can start a trip");
        }

        if (!GeometryUtils.isValidCoordinate(request.getLat(), request.getLon())) {
            throw new BadRequestException("Valid GPS coordinates are required to start a trip", "INVALID_COORDINATES");
        }
        if (request.getAccuracy() != null && request.getAccuracy() > appProperties.getTracking().getMaxAccuracyMeters()) {
            throw new BadRequestException(
                    "GPS accuracy is currently too poor (" + Math.round(request.getAccuracy()) + "m). Please wait for a clearer GPS signal.",
                    "POOR_GPS_ACCURACY");
        }

        if (tripRepository.existsByDriverIdAndStatus(driverId, TripStatus.ACTIVE)) {
            throw new ConflictException(
                    "You already have an active trip. Stop or interrupt it before starting a new trip.",
                    "ACTIVE_TRIP_DRIVER_EXISTS");
        }

        Bus bus = busRepository.findByIdAndDriverId(request.getBusId(), driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found or does not belong to you", "BUS_NOT_FOUND"));

        if (tripRepository.existsByBusIdAndStatus(bus.getId(), TripStatus.ACTIVE)) {
            throw new ConflictException("This bus is already assigned to an active trip.", "ACTIVE_TRIP_BUS_EXISTS");
        }

        Route route = routeRepository.findByIdAndDriverId(request.getRouteId(), driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found or does not belong to you", "ROUTE_NOT_FOUND"));

        if (!route.isConfirmed()) {
            throw new BadRequestException("Route must be previewed and confirmed before starting a trip.", "ROUTE_NOT_CONFIRMED");
        }

        List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(route.getId());
        LocationService.SegmentMatchResult initialMatch = locationService.matchOntoSegments(
                request.getLat(), request.getLon(),
                request.getHeading(), request.getSpeed(),
                segments, 0, 0.0, locationService.effectiveMaxDeviationMeters(request.getAccuracy()));

        Instant now = Instant.now();
        String sessionId = (request.getTrackingSessionId() != null && !request.getTrackingSessionId().isBlank())
                ? request.getTrackingSessionId().trim()
                : UUID.randomUUID().toString();

        Trip trip = Trip.builder()
                .driver(driver)
                .bus(bus)
                .route(route)
                .confirmedRouteSnapshot(route.getRouteGeometry().copy())
                .routeVersion(route.getRouteVersion())
                .status(TripStatus.ACTIVE)
                .trackingStatus(TrackingStatus.LIVE)
                .startedAt(now)
                .latestLocation(GeometryUtils.createPoint(request.getLat(), request.getLon()))
                .latestSpeed(request.getSpeed())
                .latestHeading(request.getHeading())
                .latestAccuracy(request.getAccuracy())
                .lastUpdatedAt(now)
                .lastSequenceNumber(0L)
                .trackingSessionId(sessionId)
                .routeProgressMeters(initialMatch.progressMeters())
                .currentSegmentIndex(initialMatch.segmentIndex())
                .routeDeviationStatus(initialMatch.deviationStatus())
                .build();

        trip = tripRepository.saveAndFlush(trip);

        eventPublisher.notifySearchWatchers("TRIP_STARTED", trip.getId());
        return toTripResponse(trip);
    }

    @Transactional(readOnly = true)
    public Optional<TripResponse> getActiveTrip(UUID driverId) {
        return tripRepository.findActiveByDriverId(driverId, TripStatus.ACTIVE)
                .map(this::toTripResponse);
    }

    @Transactional(readOnly = true)
    public TripResponse getTrip(UUID driverId, UUID tripId) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));
        if (!trip.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You do not have access to this trip");
        }
        return toTripResponse(trip);
    }

    @Transactional(readOnly = true)
    public PageResponse<TripResponse> getTripHistory(UUID driverId, Pageable pageable) {
        Page<TripResponse> page = tripRepository.findByDriverIdWithDetails(driverId, pageable)
                .map(this::toTripResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public TripResponse stopTrip(UUID driverId, UUID tripId) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));
        if (!trip.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You are not authorized to stop this trip");
        }
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("Only active trips can be stopped", "TRIP_NOT_ACTIVE");
        }

        Instant now = Instant.now();
        trip.setStatus(TripStatus.COMPLETED);
        trip.setEndedAt(now);
        trip = tripRepository.save(trip);

        endActivePassengerTrackingForTrip(tripId, now, "Bus trip completed by driver");
        expireAndNotifyPendingPickups(tripId, now);

        eventPublisher.publishStatus(tripId, TripStatusEvent.builder()
                .tripId(tripId)
                .status(TripStatus.COMPLETED)
                .trackingStatus(trip.getTrackingStatus())
                .endedAt(now)
                .message("Bus trip has ended.")
                .timestamp(now)
                .build());
        eventPublisher.notifySearchWatchers("TRIP_COMPLETED", tripId);

        return toTripResponse(trip);
    }

    @Transactional
    public TripResponse interruptTrip(UUID driverId, UUID tripId, InterruptTripRequest request) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));
        if (!trip.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You are not authorized to interrupt this trip");
        }
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("Only active trips can be marked interrupted", "TRIP_NOT_ACTIVE");
        }

        Instant now = Instant.now();
        trip.setStatus(TripStatus.INTERRUPTED);
        trip.setEndedAt(now);
        trip.setInterruptionReason(request.getReason().trim());
        trip = tripRepository.save(trip);

        endActivePassengerTrackingForTrip(tripId, now, "Bus trip interrupted: " + request.getReason().trim());
        expireAndNotifyPendingPickups(tripId, now);

        eventPublisher.publishStatus(tripId, TripStatusEvent.builder()
                .tripId(tripId)
                .status(TripStatus.INTERRUPTED)
                .trackingStatus(trip.getTrackingStatus())
                .interruptionReason(trip.getInterruptionReason())
                .endedAt(now)
                .message("Trip interrupted: " + trip.getInterruptionReason())
                .timestamp(now)
                .build());
        eventPublisher.notifySearchWatchers("TRIP_INTERRUPTED", tripId);

        return toTripResponse(trip);
    }

    @Transactional
    public TripResponse updateTripRoute(UUID driverId, UUID tripId, RouteSaveRequest request) {
        Trip trip = tripRepository.findByIdWithDetails(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));
        if (!trip.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You are not authorized to update this trip's route");
        }
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("Cannot update route for a non-active trip", "TRIP_NOT_ACTIVE");
        }

        request.setConfirmed(true);
        Route updatedRoute = routeService.applyRouteChanges(trip.getRoute(), request);

        trip.setConfirmedRouteSnapshot(updatedRoute.getRouteGeometry().copy());
        trip.setRouteVersion(updatedRoute.getRouteVersion());
        trip.setRouteDeviationStatus(RouteDeviationStatus.ON_ROUTE);
        if (trip.getLatestLocation() != null) {
            List<RouteSegment> segments = routeSegmentRepository.findByRouteIdOrderBySegmentOrderAsc(updatedRoute.getId());
            LocationService.SegmentMatchResult match = locationService.matchOntoSegments(
                    trip.getLatestLocation().getY(), trip.getLatestLocation().getX(),
                    trip.getLatestHeading(), trip.getLatestSpeed(),
                    segments, 0, 0.0, locationService.effectiveMaxDeviationMeters(trip.getLatestAccuracy()));
            trip.setRouteProgressMeters(match.progressMeters());
            trip.setCurrentSegmentIndex(match.segmentIndex());
            trip.setRouteDeviationStatus(match.deviationStatus());
        }
        trip = tripRepository.save(trip);

        TripResponse response = toTripResponse(trip);
        eventPublisher.publishRouteUpdate(tripId, TripRouteEvent.builder()
                .tripId(tripId)
                .routeVersion(updatedRoute.getRouteVersion())
                .startName(updatedRoute.getStartName())
                .destinationName(updatedRoute.getDestinationName())
                .distanceMeters(updatedRoute.getDistanceMeters())
                .estimatedDurationSeconds(updatedRoute.getEstimatedDurationSeconds())
                .coordinates(response.getCoordinates())
                .stops(response.getStops())
                .timestamp(Instant.now())
                .build());
        eventPublisher.notifySearchWatchers("ROUTE_UPDATED", tripId);
        return response;
    }

    private void endActivePassengerTrackingForTrip(UUID tripId, Instant now, String reason) {
        List<PassengerTrackingHistory> activeTrackings =
                trackingHistoryRepository.findByTripIdAndStatus(tripId, PassengerTrackingStatus.TRACKING);
        for (PassengerTrackingHistory tracking : activeTrackings) {
            // Keep passenger tracking lifecycle distinct: mark BUS_TRIP_ENDED, never assume boarding/arrival
            tracking.setStatus(PassengerTrackingStatus.BUS_TRIP_ENDED);
            tracking.setTrackingEndedAt(now);
        }
        if (!activeTrackings.isEmpty()) {
            trackingHistoryRepository.saveAll(activeTrackings);
        }
    }

    private void expireAndNotifyPendingPickups(UUID tripId, Instant now) {
        List<PickupRequest> pending = pickupRequestRepository
                .findByTripIdAndStatusWithDetails(tripId, PickupRequestStatus.PENDING);
        if (pending.isEmpty()) {
            return;
        }
        for (PickupRequest pr : pending) {
            pr.setStatus(PickupRequestStatus.EXPIRED);
            pr.setRespondedAt(now);
        }
        pickupRequestRepository.saveAll(pending);
        for (PickupRequest pr : pending) {
            PickupRequestResponse event = PickupService.mapToResponse(pr);
            eventPublisher.sendPickupRequestEvent(pr.getPassenger().getId(), event);
            eventPublisher.sendPickupRequestEvent(pr.getDriver().getId(), event);
        }
    }

    public TripResponse toTripResponse(Trip trip) {
        Route route = trip.getRoute();
        List<RouteStopDto> stops = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId()).stream()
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

        List<ApprovedPickupPointDto> pickupPoints = approvedPickupPointRepository
                .findByRouteIdOrderByRouteProgressMetersAsc(route.getId()).stream()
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

        return TripResponse.builder()
                .id(trip.getId())
                .driverId(trip.getDriver().getId())
                .driverName(trip.getDriver().getFullName())
                .busId(trip.getBus().getId())
                .busName(trip.getBus().getBusName())
                .registrationNumber(trip.getBus().getRegistrationNumber())
                .routeId(route.getId())
                .routeName(route.getRouteName())
                .startName(route.getStartName())
                .destinationName(route.getDestinationName())
                .startLat(route.getStartLocation().getY())
                .startLon(route.getStartLocation().getX())
                .destinationLat(route.getDestinationLocation().getY())
                .destinationLon(route.getDestinationLocation().getX())
                .distanceMeters(route.getDistanceMeters())
                .estimatedDurationSeconds(route.getEstimatedDurationSeconds())
                .pickupPolicy(route.getPickupPolicy())
                .routeVersion(trip.getRouteVersion())
                .status(trip.getStatus())
                .trackingStatus(trip.getTrackingStatus())
                .startedAt(trip.getStartedAt())
                .endedAt(trip.getEndedAt())
                .latestLat(trip.getLatestLocation() != null ? trip.getLatestLocation().getY() : null)
                .latestLon(trip.getLatestLocation() != null ? trip.getLatestLocation().getX() : null)
                .latestSpeed(trip.getLatestSpeed())
                .latestHeading(trip.getLatestHeading())
                .latestAccuracy(trip.getLatestAccuracy())
                .lastUpdatedAt(trip.getLastUpdatedAt())
                .routeProgressMeters(trip.getRouteProgressMeters())
                .currentSegmentIndex(trip.getCurrentSegmentIndex())
                .routeDeviationStatus(trip.getRouteDeviationStatus())
                .interruptionReason(trip.getInterruptionReason())
                .trackingSessionId(trip.getTrackingSessionId())
                .lastSequenceNumber(trip.getLastSequenceNumber())
                .coordinates(GeometryUtils.extractOrderedLineCoordinates(trip.getConfirmedRouteSnapshot()))
                .stops(stops)
                .approvedPickupPoints(pickupPoints)
                .build();
    }
}
