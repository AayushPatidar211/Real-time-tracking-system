package com.transport.websocket;

import com.transport.dto.request.CreatePickupRequestDto;
import com.transport.dto.request.GpsLocationUpdateRequest;
import com.transport.dto.request.RespondPickupRequestDto;
import com.transport.dto.response.TripLocationEvent;
import com.transport.dto.response.TripResponse;
import com.transport.dto.response.TripStatusEvent;
import com.transport.exception.ApiException;
import com.transport.security.UserPrincipal;
import com.transport.service.LocationService;
import com.transport.service.PickupService;
import com.transport.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.Instant;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
@Slf4j
public class TripWebSocketController {

    private final LocationService locationService;
    private final TripService tripService;
    private final PickupService pickupService;
    private final TripEventPublisher eventPublisher;

    @MessageMapping("/trip/{tripId}/location")
    public void handleLocationUpdate(
            @DestinationVariable UUID tripId,
            @Valid @Payload GpsLocationUpdateRequest payload,
            Principal principal
    ) {
        UserPrincipal user = extractUser(principal);
        TripLocationEvent result = locationService.processGpsUpdate(user.getId(), tripId, payload);
        if (!result.isAccepted()) {
            eventPublisher.sendErrorToUser(user.getId(), result.getRejectionReason(),
                    "GPS update rejected: " + result.getRejectionReason());
        }
    }

    @MessageMapping("/trip/{tripId}/sync")
    public void handleTripSync(
            @DestinationVariable UUID tripId,
            Principal principal
    ) {
        UserPrincipal user = extractUser(principal);
        TripResponse trip = tripService.getTrip(user.getId(), tripId);
        eventPublisher.publishStatus(tripId, TripStatusEvent.builder()
                .tripId(tripId)
                .status(trip.getStatus())
                .trackingStatus(trip.getTrackingStatus())
                .interruptionReason(trip.getInterruptionReason())
                .endedAt(trip.getEndedAt())
                .message("Trip state synchronized")
                .timestamp(Instant.now())
                .build());
        if (trip.getLatestLat() != null && trip.getLatestLon() != null) {
            eventPublisher.publishLocation(tripId, TripLocationEvent.builder()
                    .tripId(tripId)
                    .lat(trip.getLatestLat())
                    .lon(trip.getLatestLon())
                    .speed(trip.getLatestSpeed())
                    .heading(trip.getLatestHeading())
                    .accuracy(trip.getLatestAccuracy())
                    .trackingStatus(trip.getTrackingStatus())
                    .routeProgressMeters(trip.getRouteProgressMeters())
                    .currentSegmentIndex(trip.getCurrentSegmentIndex())
                    .routeDeviationStatus(trip.getRouteDeviationStatus())
                    .lastUpdatedAt(trip.getLastUpdatedAt())
                    .sequenceNumber(trip.getLastSequenceNumber())
                    .trackingSessionId(trip.getTrackingSessionId())
                    .accepted(true)
                    .build());
        }
    }

    @MessageMapping("/pickup/request")
    public void handlePickupRequest(
            @Valid @Payload CreatePickupRequestDto payload,
            Principal principal
    ) {
        UserPrincipal user = extractUser(principal);
        pickupService.createPickupRequest(user.getId(), payload);
    }

    @MessageMapping("/pickup/respond")
    public void handlePickupRespond(
            @Valid @Payload RespondPickupRequestDto payload,
            Principal principal
    ) {
        UserPrincipal user = extractUser(principal);
        if (payload.getRequestId() == null) {
            eventPublisher.sendErrorToUser(user.getId(), "MISSING_REQUEST_ID", "Pickup request ID is required");
            return;
        }
        pickupService.respondToPickupRequest(user.getId(), payload.getRequestId(), payload);
    }

    @MessageExceptionHandler(ApiException.class)
    public void handleApiException(ApiException ex, Principal principal) {
        if (principal != null) {
            UserPrincipal user = extractUser(principal);
            eventPublisher.sendErrorToUser(user.getId(), ex.getCode(), ex.getMessage());
        }
    }

    private UserPrincipal extractUser(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof UserPrincipal userPrincipal) {
            return userPrincipal;
        }
        throw new IllegalStateException("Authenticated UserPrincipal not found on STOMP session");
    }
}
