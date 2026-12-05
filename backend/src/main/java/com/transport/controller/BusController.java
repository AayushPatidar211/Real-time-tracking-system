package com.transport.controller;

import com.transport.dto.request.BusRequest;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.BusResponse;
import com.transport.security.UserPrincipal;
import com.transport.service.BusService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/buses")
@RequiredArgsConstructor
public class BusController {

    private final BusService busService;

    @PostMapping
    public ResponseEntity<ApiResponse<BusResponse>> createBus(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody BusRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bus registered successfully", busService.createBus(principal.getId(), request)));
    }

    @GetMapping("/my-buses")
    public ResponseEntity<ApiResponse<List<BusResponse>>> getMyBuses(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(busService.getMyBuses(principal.getId())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BusResponse>> getBus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(busService.getBus(principal.getId(), id)));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<BusResponse>> updateBus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody BusRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Bus updated successfully",
                busService.updateBus(principal.getId(), id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteBus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        busService.deleteBus(principal.getId(), id);
        return ResponseEntity.ok(ApiResponse.ok("Bus removed successfully", null));
    }
}
