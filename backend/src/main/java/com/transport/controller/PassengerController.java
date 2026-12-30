package com.transport.controller;

import com.transport.dto.request.PassengerSearchRequest;
import com.transport.dto.request.StartPassengerTrackingRequest;
import com.transport.dto.response.*;
import com.transport.security.UserPrincipal;
import com.transport.service.HistoryService;
import com.transport.service.RouteMatchingService;
import com.transport.service.TrackingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/passenger")
@RequiredArgsConstructor
public class PassengerController {

    private final RouteMatchingService routeMatchingService;
    private final TrackingService trackingService;
    private final HistoryService historyService;

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<List<AvailableBusResponse>>> searchBuses(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PassengerSearchRequest request
    ) {
        UUID passengerId = principal != null ? principal.getId() : null;
        List<AvailableBusResponse> buses = routeMatchingService.searchAvailableBuses(passengerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Bus search completed", buses));
    }

    @PostMapping("/public/live-tracking")
    public ResponseEntity<ApiResponse<PassengerTrackingResponse>> getPublicLiveTracking(
            @Valid @RequestBody StartPassengerTrackingRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Public live tracking snapshot retrieved",
                trackingService.getPublicLiveTrackingSnapshot(request)));
    }

    @GetMapping("/public/trips/{tripId}")
    public ResponseEntity<ApiResponse<PassengerTrackingResponse>> getPublicTripSnapshot(
            @PathVariable UUID tripId,
            @RequestParam(required = false) Double pickupLat,
            @RequestParam(required = false) Double pickupLon,
            @RequestParam(required = false) String pickupName,
            @RequestParam(required = false) Double destLat,
            @RequestParam(required = false) Double destLon,
            @RequestParam(required = false) String destinationName
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                trackingService.getPublicTripSnapshot(
                        tripId, pickupLat, pickupLon, pickupName, destLat, destLon, destinationName)));
    }

    @PostMapping("/tracking/start")
    public ResponseEntity<ApiResponse<PassengerTrackingResponse>> startTracking(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StartPassengerTrackingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Live tracking started",
                        trackingService.startTracking(principal.getId(), request)));
    }

    @GetMapping("/tracking/active")
    public ResponseEntity<ApiResponse<List<PassengerTrackingResponse>>> getActiveTracking(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(trackingService.getActiveTracking(principal.getId())));
    }

    @PostMapping("/tracking/{id}/stop")
    public ResponseEntity<ApiResponse<PassengerTrackingResponse>> stopTracking(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Tracking stopped",
                trackingService.stopTracking(principal.getId(), id)));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PageResponse<PassengerTrackingResponse>>> getHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return ResponseEntity.ok(ApiResponse.ok(
                historyService.getPassengerHistory(principal.getId(), PageRequest.of(Math.max(page, 0), safeSize))));
    }

    @GetMapping("/history/{id}")
    public ResponseEntity<ApiResponse<PassengerTrackingResponse>> getHistoryDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(trackingService.getTrackingDetail(principal.getId(), id)));
    }

    @DeleteMapping("/history/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        historyService.deletePassengerHistory(principal.getId(), id);
        return ResponseEntity.ok(ApiResponse.ok("Tracking history record deleted", null));
    }
}
