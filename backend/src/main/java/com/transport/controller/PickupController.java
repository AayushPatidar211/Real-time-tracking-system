package com.transport.controller;

import com.transport.dto.request.CreatePickupRequestDto;
import com.transport.dto.request.RespondPickupRequestDto;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.PageResponse;
import com.transport.dto.response.PickupRequestResponse;
import com.transport.security.UserPrincipal;
import com.transport.service.PickupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/pickup-requests")
@RequiredArgsConstructor
public class PickupController {

    private final PickupService pickupService;

    @PostMapping
    public ResponseEntity<ApiResponse<PickupRequestResponse>> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreatePickupRequestDto request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Pickup request sent",
                        pickupService.createPickupRequest(principal.getId(), request)));
    }

    @GetMapping("/my-requests")
    public ResponseEntity<ApiResponse<PageResponse<PickupRequestResponse>>> myRequests(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return ResponseEntity.ok(ApiResponse.ok(
                pickupService.getMyRequests(principal.getId(), principal.getRole(),
                        PageRequest.of(Math.max(page, 0), safeSize))));
    }

    @PatchMapping("/{id}/respond")
    public ResponseEntity<ApiResponse<PickupRequestResponse>> respond(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody RespondPickupRequestDto request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Pickup request updated",
                pickupService.respondToPickupRequest(principal.getId(), id, request)));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<PickupRequestResponse>> cancel(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Pickup request cancelled",
                pickupService.cancelPickupRequest(principal.getId(), id)));
    }
}
