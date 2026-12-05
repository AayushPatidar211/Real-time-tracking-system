package com.transport.controller;

import com.transport.dto.request.GpsLocationUpdateRequest;
import com.transport.dto.request.InterruptTripRequest;
import com.transport.dto.request.RouteSaveRequest;
import com.transport.dto.request.StartTripRequest;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.PageResponse;
import com.transport.dto.response.TripLocationEvent;
import com.transport.dto.response.TripResponse;
import com.transport.security.UserPrincipal;
import com.transport.service.LocationService;
import com.transport.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;
    private final LocationService locationService;

    @PostMapping("/start")
    public ResponseEntity<ApiResponse<TripResponse>> startTrip(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StartTripRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Trip started successfully", tripService.startTrip(principal.getId(), request)));
    }

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<TripResponse>> getActiveTrip(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        TripResponse active = tripService.getActiveTrip(principal.getId()).orElse(null);
        return ResponseEntity.ok(ApiResponse.ok(active));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PageResponse<TripResponse>>> getHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return ResponseEntity.ok(ApiResponse.ok(
                tripService.getTripHistory(principal.getId(), PageRequest.of(Math.max(page, 0), safeSize))));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TripResponse>> getTrip(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(tripService.getTrip(principal.getId(), id)));
    }

    @PostMapping("/{id}/stop")
    public ResponseEntity<ApiResponse<TripResponse>> stopTrip(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Trip completed", tripService.stopTrip(principal.getId(), id)));
    }

    @PostMapping("/{id}/interrupt")
    public ResponseEntity<ApiResponse<TripResponse>> interruptTrip(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody InterruptTripRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Trip marked as interrupted",
                tripService.interruptTrip(principal.getId(), id, request)));
    }

    @PostMapping("/{id}/update-route")
    public ResponseEntity<ApiResponse<TripResponse>> updateRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody RouteSaveRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Trip route updated",
                tripService.updateTripRoute(principal.getId(), id, request)));
    }

    @PostMapping("/{id}/location")
    public ResponseEntity<ApiResponse<TripLocationEvent>> updateLocation(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody GpsLocationUpdateRequest request
    ) {
        TripLocationEvent event = locationService.processGpsUpdate(principal.getId(), id, request);
        return ResponseEntity.ok(ApiResponse.ok(event));
    }
}
