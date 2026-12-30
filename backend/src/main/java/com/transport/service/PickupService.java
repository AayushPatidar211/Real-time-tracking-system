package com.transport.service;

import com.transport.config.AppProperties;
import com.transport.dto.request.CreatePickupRequestDto;
import com.transport.dto.request.RespondPickupRequestDto;
import com.transport.dto.response.PageResponse;
import com.transport.dto.response.PickupRequestResponse;
import com.transport.entity.PickupRequest;
import com.transport.entity.RouteSegment;
import com.transport.entity.Trip;
import com.transport.entity.User;
import com.transport.enums.PickupRequestStatus;
import com.transport.enums.TripStatus;
import com.transport.enums.UserRole;
import com.transport.exception.BadRequestException;
import com.transport.exception.ConflictException;
import com.transport.exception.ForbiddenException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.PickupRequestRepository;
import com.transport.repository.RouteSegmentRepository;
import com.transport.repository.TripRepository;
import com.transport.repository.UserRepository;
import com.transport.util.GeometryUtils;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PickupService {

    private static final String DISCLAIMER =
            "Driver acknowledgement indicates pickup awareness only and does not guarantee boarding or seat availability.";

    private final PickupRequestRepository pickupRequestRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final RouteMatchingService routeMatchingService;
    private final AppProperties appProperties;
    private final TripEventPublisher eventPublisher;

    @Transactional
    public PickupRequestResponse createPickupRequest(UUID passengerId, CreatePickupRequestDto request) {
        User passenger = userRepository.findById(passengerId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger account not found"));

        Trip trip = tripRepository.findByIdWithDetails(request.getTripId())
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found", "TRIP_NOT_FOUND"));

        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new BadRequestException("Cannot send a pickup request for an inactive trip", "TRIP_NOT_ACTIVE");
        }

        if (!GeometryUtils.isValidCoordinate(request.getLat(), request.getLon())) {
            throw new BadRequestException("Valid pickup coordinates are required", "INVALID_COORDINATES");
        }

        double pickupRadius = appProperties.getTracking().getPickupMatchRadiusMeters();
        List<RouteSegment> segments = routeSegmentRepository
                .findByRouteIdOrderBySegmentOrderAsc(trip.getRoute().getId());
        if (!segments.isEmpty()) {
            List<RouteMatchingService.SegmentProjection> projections = routeMatchingService
                    .findLocalMinimumProjections(request.getLat(), request.getLon(), segments, pickupRadius);
            if (projections.isEmpty()) {
                throw new BadRequestException(
                        "Requested pickup location is outside the route corridor.",
                        "PICKUP_OUT_OF_ROUTE_RANGE");
            }
            boolean hasUpcomingPass = projections.stream()
                    .anyMatch(proj -> proj.progressMeters() + 120.0 >= trip.getRouteProgressMeters());
            if (!hasUpcomingPass) {
                throw new BadRequestException(
                        "The bus has already passed your requested pickup location.",
                        "PICKUP_OUT_OF_ROUTE_RANGE");
            }
        }

        if (pickupRequestRepository.findByTripIdAndPassengerIdAndStatus(
                trip.getId(), passengerId, PickupRequestStatus.PENDING).isPresent()) {
            throw new ConflictException(
                    "You already have a pending pickup request for this trip.",
                    "PENDING_PICKUP_EXISTS");
        }

        Instant now = Instant.now();
        PickupRequest entity = PickupRequest.builder()
                .passenger(passenger)
                .driver(trip.getDriver())
                .trip(trip)
                .pickupLocation(GeometryUtils.createPoint(request.getLat(), request.getLon()))
                .pickupName(request.getPickupName() != null ? request.getPickupName().trim() : "Roadside Pickup")
                .note(request.getNote() != null ? request.getNote().trim() : null)
                .status(PickupRequestStatus.PENDING)
                .requestedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(5)))
                .build();

        entity = pickupRequestRepository.save(entity);
        PickupRequestResponse response = toResponse(entity);
        eventPublisher.sendPickupRequestEvent(trip.getDriver().getId(), response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<PickupRequestResponse> getMyRequests(UUID userId, UserRole role, Pageable pageable) {
        Page<PickupRequestResponse> page = (role == UserRole.DRIVER
                ? pickupRequestRepository.findByDriverIdWithDetails(userId, pageable)
                : pickupRequestRepository.findByPassengerIdWithDetails(userId, pageable))
                .map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public PickupRequestResponse respondToPickupRequest(UUID driverId, UUID requestId, RespondPickupRequestDto dto) {
        PickupRequest pr = pickupRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Pickup request not found", "PICKUP_REQUEST_NOT_FOUND"));

        if (!pr.getDriver().getId().equals(driverId)) {
            throw new ForbiddenException("You are not authorized to respond to this pickup request");
        }
        if (pr.getStatus() != PickupRequestStatus.PENDING) {
            throw new BadRequestException("This pickup request is no longer pending", "PICKUP_NOT_PENDING");
        }
        if (dto.getStatus() != PickupRequestStatus.ACKNOWLEDGED && dto.getStatus() != PickupRequestStatus.DECLINED) {
            throw new BadRequestException("Response status must be ACKNOWLEDGED or DECLINED", "INVALID_PICKUP_DECISION");
        }

        Instant now = Instant.now();
        if (pr.getExpiresAt().isBefore(now)) {
            pr.setStatus(PickupRequestStatus.EXPIRED);
            pickupRequestRepository.save(pr);
            throw new BadRequestException("Pickup request has already expired", "PICKUP_EXPIRED");
        }

        pr.setStatus(dto.getStatus());
        pr.setRespondedAt(now);
        pr = pickupRequestRepository.save(pr);

        PickupRequestResponse response = toResponse(pr);
        eventPublisher.sendPickupRequestEvent(pr.getPassenger().getId(), response);
        return response;
    }

    @Transactional
    public PickupRequestResponse cancelPickupRequest(UUID passengerId, UUID requestId) {
        PickupRequest pr = pickupRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Pickup request not found", "PICKUP_REQUEST_NOT_FOUND"));

        if (!pr.getPassenger().getId().equals(passengerId)) {
            throw new ForbiddenException("You are not authorized to cancel this pickup request");
        }
        if (pr.getStatus() != PickupRequestStatus.PENDING) {
            throw new BadRequestException("Only pending pickup requests can be cancelled", "PICKUP_NOT_PENDING");
        }

        pr.setStatus(PickupRequestStatus.CANCELLED);
        pr.setRespondedAt(Instant.now());
        pr = pickupRequestRepository.save(pr);

        PickupRequestResponse response = toResponse(pr);
        eventPublisher.sendPickupRequestEvent(pr.getDriver().getId(), response);
        return response;
    }

    public PickupRequestResponse toResponse(PickupRequest pr) {
        return mapToResponse(pr);
    }

    public static PickupRequestResponse mapToResponse(PickupRequest pr) {
        Trip trip = pr.getTrip();
        return PickupRequestResponse.builder()
                .id(pr.getId())
                .tripId(trip.getId())
                .busId(trip.getBus().getId())
                .busName(trip.getBus().getBusName())
                .registrationNumber(trip.getBus().getRegistrationNumber())
                .routeName(trip.getRoute().getRouteName())
                .passengerId(pr.getPassenger().getId())
                .passengerName(pr.getPassenger().getFullName())
                .driverId(pr.getDriver().getId())
                .pickupLat(pr.getPickupLocation().getY())
                .pickupLon(pr.getPickupLocation().getX())
                .pickupName(pr.getPickupName())
                .note(pr.getNote())
                .status(pr.getStatus())
                .requestedAt(pr.getRequestedAt())
                .respondedAt(pr.getRespondedAt())
                .expiresAt(pr.getExpiresAt())
                .disclaimer(DISCLAIMER)
                .build();
    }
}
