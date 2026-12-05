package com.transport.controller;

import com.transport.dto.request.LocationRouteRequest;
import com.transport.dto.request.WalkingRouteRequest;
import com.transport.dto.response.ApiResponse;
import com.transport.dto.response.GeoapifyRouteOptionDto;
import com.transport.dto.response.GeocodingPlaceDto;
import com.transport.service.GeoapifyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1/locations")
@RequiredArgsConstructor
public class LocationController {

    private final GeoapifyService geoapifyService;

    @GetMapping("/autocomplete")
    public ResponseEntity<ApiResponse<List<GeocodingPlaceDto>>> autocomplete(
            @RequestParam String text,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon
    ) {
        return ResponseEntity.ok(ApiResponse.ok(geoapifyService.autocomplete(text, lat, lon)));
    }

    @GetMapping("/geocode")
    public ResponseEntity<ApiResponse<List<GeocodingPlaceDto>>> geocode(@RequestParam String text) {
        return ResponseEntity.ok(ApiResponse.ok(geoapifyService.geocode(text)));
    }

    @GetMapping("/reverse")
    public ResponseEntity<ApiResponse<GeocodingPlaceDto>> reverse(
            @RequestParam double lat,
            @RequestParam double lon
    ) {
        return ResponseEntity.ok(ApiResponse.ok(geoapifyService.reverseGeocode(lat, lon)));
    }

    @GetMapping("/places")
    public ResponseEntity<ApiResponse<List<GeocodingPlaceDto>>> places(
            @RequestParam double lat,
            @RequestParam double lon,
            @RequestParam(defaultValue = "1000") int radiusMeters,
            @RequestParam(defaultValue = "public_transport") String categories
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                geoapifyService.findNearbyPlaces(lat, lon, radiusMeters, categories)));
    }

    @PostMapping("/route")
    public ResponseEntity<ApiResponse<List<GeoapifyRouteOptionDto>>> route(
            @Valid @RequestBody LocationRouteRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                geoapifyService.calculateRoute(request.getWaypoints(), request.getMode(), request.isAlternatives())));
    }

    @PostMapping("/walking-route")
    public ResponseEntity<ApiResponse<GeoapifyRouteOptionDto>> walkingRoute(
            @Valid @RequestBody WalkingRouteRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                geoapifyService.calculateWalkingRoute(request.getOrigin(), request.getDestination())));
    }

    @GetMapping("/map-config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> mapConfig() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "tileUrlTemplate", "/api/v1/locations/tiles/{z}/{x}/{y}.png",
                "geoapifyConfigured", geoapifyService.isConfigured(),
                "attribution", "Powered by Geoapify | OpenStreetMap contributors"
        )));
    }

    @GetMapping(value = "/tiles/{z}/{x}/{y}.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> tile(
            @PathVariable int z,
            @PathVariable int x,
            @PathVariable int y
    ) {
        byte[] png = geoapifyService.fetchTilePng(z, x, y);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(6, TimeUnit.HOURS).cachePublic())
                .contentType(MediaType.IMAGE_PNG)
                .body(png);
    }
}
