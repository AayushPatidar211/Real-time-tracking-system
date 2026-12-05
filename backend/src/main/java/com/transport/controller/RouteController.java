package com.transport.controller;

import com.transport.dto.request.RoutePreviewRequest;
import com.transport.dto.request.RouteSaveRequest;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.RoutePreviewResponse;
import com.transport.dto.response.RouteResponse;
import com.transport.security.UserPrincipal;
import com.transport.service.RouteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;

    @PostMapping("/preview")
    public ResponseEntity<ApiResponse<RoutePreviewResponse>> previewRoute(
            @Valid @RequestBody RoutePreviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Route preview generated", routeService.previewRoute(request)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RouteResponse>> createRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RouteSaveRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Route saved successfully", routeService.createRoute(principal.getId(), request)));
    }

    @GetMapping("/my-routes")
    public ResponseEntity<ApiResponse<List<RouteResponse>>> getMyRoutes(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(routeService.getMyRoutes(principal.getId())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RouteResponse>> getRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(routeService.getRoute(principal.getId(), id)));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<RouteResponse>> updateRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody RouteSaveRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Route updated",
                routeService.updateRoute(principal.getId(), id, request)));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<ApiResponse<RouteResponse>> confirmRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Route confirmed",
                routeService.confirmRoute(principal.getId(), id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteRoute(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        routeService.deleteRoute(principal.getId(), id);
        return ResponseEntity.ok(ApiResponse.ok("Route deleted", null));
    }
}
