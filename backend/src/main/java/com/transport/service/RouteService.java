package com.transport.service;

import com.transport.dto.request.CoordinateDto;
import com.transport.dto.request.RoutePreviewRequest;
import com.transport.dto.request.RouteSaveRequest;
import com.transport.dto.response.*;
import com.transport.entity.*;
import com.transport.enums.ApprovalStatus;
import com.transport.enums.PickupPolicy;
import com.transport.enums.TripStatus;
import com.transport.exception.BadRequestException;
import com.transport.exception.ConflictException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.*;
import com.transport.util.GeometryUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RouteService {

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final ApprovedPickupPointRepository approvedPickupPointRepository;
    private final ApprovedPickupZoneRepository approvedPickupZoneRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final GeoapifyService geoapifyService;

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    public RoutePreviewResponse previewRoute(RoutePreviewRequest request) {
        if (request == null || request.getStart() == null) {
            throw new BadRequestException("Origin (starting location) is required.", "MISSING_ORIGIN");
        }
        if (request.getDestination() == null) {
            throw new BadRequestException("Destination location is required.", "MISSING_DESTINATION");
        }
        validateCoordinateDto(request.getStart(), "Origin");
        validateCoordinateDto(request.getDestination(), "Destination");
        if (request.getStops() != null) {
            for (int i = 0; i < request.getStops().size(); i++) {
                RoutePreviewRequest.StopInputDto stop = request.getStops().get(i);
                if (stop == null) {
                    throw new BadRequestException("Stop #" + (i + 1) + " coordinates are required.", "INVALID_COORDINATES");
                }
                validateLatLon(stop.getLat(), stop.getLon(), "Stop #" + (i + 1));
            }
        }
        if ((request.getStops() == null || request.getStops().isEmpty())
                && GeometryUtils.haversineMeters(
                        request.getStart().getLat(), request.getStart().getLon(),
                        request.getDestination().getLat(), request.getDestination().getLon()) < 10.0) {
            throw new BadRequestException("Origin and destination cannot be the same location.", "IDENTICAL_ORIGIN_DESTINATION");
        }

        List<CoordinateDto> waypoints = buildWaypoints(request.getStart(), request.getStops(), request.getDestination());
        List<GeoapifyRouteOptionDto> options = geoapifyService.calculateRoute(
                waypoints, "drive", request.isAlternatives() && waypoints.size() == 2);

        GeoapifyRouteOptionDto primary = options.get(0);
        List<RouteSegment> tempSegments = buildRouteSegments(
                null, primary.getCoordinates(), primary.getDistanceMeters(), primary.getEstimatedDurationSeconds());

        List<RouteStopDto> previewStops = new ArrayList<>();
        int cursor = 0;
        if (request.getStops() != null) {
            for (int i = 0; i < request.getStops().size(); i++) {
                RoutePreviewRequest.StopInputDto s = request.getStops().get(i);
                ProjectionResult proj = projectSequentially(s.getLat(), s.getLon(), tempSegments, cursor);
                cursor = proj.segmentIndex();
                previewStops.add(RouteStopDto.builder()
                        .stopName(s.getStopName().trim())
                        .lat(s.getLat())
                        .lon(s.getLon())
                        .stopOrder(i + 1)
                        .routeProgressMeters(proj.routeProgressMeters())
                        .pickupAllowed(s.isPickupAllowed())
                        .dropoffAllowed(s.isDropoffAllowed())
                        .estimatedStopDurationSeconds(s.getEstimatedStopDurationSeconds() != null ? s.getEstimatedStopDurationSeconds() : 60)
                        .build());
            }
        }

        return RoutePreviewResponse.builder()
                .startName(request.getStart().getName())
                .destinationName(request.getDestination().getName())
                .routeOptions(options)
                .previewStops(previewStops)
                .build();
    }

    @Transactional
    public RouteResponse createRoute(UUID driverId, RouteSaveRequest request) {
        User driver = userRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found"));

        GeoapifyRouteOptionDto resolvedOption = resolveRouteGeometry(request);
        String serializedGeometry = GeometryUtils.serializeLines(resolvedOption.getCoordinates());

        String routeName = (request.getRouteName() != null && !request.getRouteName().isBlank())
                ? request.getRouteName().trim()
                : request.getStartName().trim() + " → " + request.getDestinationName().trim();

        Route route = Route.builder()
                .driver(driver)
                .routeName(routeName)
                .startName(request.getStartName().trim())
                .startLat(request.getStart().getLat())
                .startLon(request.getStart().getLon())
                .destinationName(request.getDestinationName().trim())
                .destLat(request.getDestination().getLat())
                .destLon(request.getDestination().getLon())
                .routeGeometry(serializedGeometry)
                .distanceMeters(resolvedOption.getDistanceMeters())
                .estimatedDurationSeconds(resolvedOption.getEstimatedDurationSeconds())
                .pickupPolicy(request.getPickupPolicy())
                .confirmed(request.isConfirmed())
                .routeVersion(1)
                .build();

        route = routeRepository.save(route);
        if (jdbcTemplate != null) {
            routeRepository.flush();
        }
        rebuildDerivedRouteData(route, request);
        return toRouteResponse(route);
    }

    @Transactional(readOnly = true)
    public List<RouteResponse> getMyRoutes(UUID driverId) {
        return routeRepository.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(driverId).stream()
                .map(this::toRouteResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RouteResponse getRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverIdAndDeletedFalse(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        return toRouteResponse(route);
    }

    @Transactional
    public RouteResponse updateRoute(UUID driverId, UUID routeId, RouteSaveRequest request) {
        Route route = routeRepository.findByIdAndDriverIdAndDeletedFalse(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));

        if (tripRepository.existsByRouteIdAndStatus(routeId, TripStatus.ACTIVE)) {
            throw new ConflictException(
                    "Use the active trip route-update flow while a trip is active on this route.",
                    "ROUTE_IN_ACTIVE_TRIP");
        }

        return toRouteResponse(applyRouteChanges(route, request));
    }

    @Transactional
    public RouteResponse confirmRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverIdAndDeletedFalse(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        route.setConfirmed(true);
        route = routeRepository.save(route);
        return toRouteResponse(route);
    }

    @Transactional
    public void deleteRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverIdAndDeletedFalse(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        if (tripRepository.existsByRouteIdAndStatus(routeId, TripStatus.ACTIVE)) {
            throw new ConflictException(
                    "Cannot delete this route while an active trip is in progress. End the trip first.",
                    "ROUTE_IN_ACTIVE_TRIP");
        }
        route.setDeleted(true);
        route.setDeletedAt(Instant.now());
        routeRepository.save(route);
    }

    @Transactional
    public Route applyRouteChanges(Route route, RouteSaveRequest request) {
        GeoapifyRouteOptionDto resolvedOption = resolveRouteGeometry(request);
        String serializedGeometry = GeometryUtils.serializeLines(resolvedOption.getCoordinates());

        String routeName = (request.getRouteName() != null && !request.getRouteName().isBlank())
                ? request.getRouteName().trim()
                : request.getStartName().trim() + " → " + request.getDestinationName().trim();

        route.setRouteName(routeName);
        route.setStartName(request.getStartName().trim());
        route.setStartLat(request.getStart().getLat());
        route.setStartLon(request.getStart().getLon());
        route.setDestinationName(request.getDestinationName().trim());
        route.setDestLat(request.getDestination().getLat());
        route.setDestLon(request.getDestination().getLon());
        route.setRouteGeometry(serializedGeometry);
        route.setDistanceMeters(resolvedOption.getDistanceMeters());
        route.setEstimatedDurationSeconds(resolvedOption.getEstimatedDurationSeconds());
        route.setPickupPolicy(request.getPickupPolicy());
        route.setConfirmed(request.isConfirmed());
        route.setRouteVersion(route.getRouteVersion() + 1);
        route = routeRepository.save(route);

        routeStopRepository.deleteByRouteId(route.getId());
        routeSegmentRepository.deleteByRouteId(route.getId());
        approvedPickupPointRepository.deleteByRouteId(route.getId());
        approvedPickupZoneRepository.deleteByRouteId(route.getId());
        routeStopRepository.flush();
        routeSegmentRepository.flush();

        rebuildDerivedRouteData(route, request);
        return route;
    }

    private void rebuildDerivedRouteData(Route route, RouteSaveRequest request) {
        List<List<List<Double>>> lines = GeometryUtils.deserializeLines(route.getRouteGeometry());
        List<RouteSegment> segments = buildRouteSegments(
                route, lines, route.getDistanceMeters(), route.getEstimatedDurationSeconds());
        saveRouteSegmentsFast(route.getId(), segments);

        List<RouteStop> stops = new ArrayList<>();
        int cursor = 0;
        if (request.getStops() != null) {
            for (int i = 0; i < request.getStops().size(); i++) {
                RoutePreviewRequest.StopInputDto s = request.getStops().get(i);
                ProjectionResult proj = projectSequentially(s.getLat(), s.getLon(), segments, cursor);
                cursor = proj.segmentIndex();
                stops.add(RouteStop.builder()
                        .route(route)
                        .stopName(s.getStopName().trim())
                        .lat(s.getLat())
                        .lon(s.getLon())
                        .stopOrder(i + 1)
                        .routeProgressMeters(proj.routeProgressMeters())
                        .pickupAllowed(s.isPickupAllowed())
                        .dropoffAllowed(s.isDropoffAllowed())
                        .estimatedStopDurationSeconds(s.getEstimatedStopDurationSeconds() != null ? s.getEstimatedStopDurationSeconds() : 60)
                        .build());
            }
        }
        routeStopRepository.saveAll(stops);

        List<ApprovedPickupPoint> pickupPoints = new ArrayList<>();
        List<ApprovedPickupZone> pickupZones = new ArrayList<>();
        if (request.getApprovedPickupPoints() != null && !request.getApprovedPickupPoints().isEmpty()) {
            for (RoutePreviewRequest.ApprovedPickupInputDto p : request.getApprovedPickupPoints()) {
                ProjectionResult proj = projectSequentially(p.getLat(), p.getLon(), segments, 0);
                ApprovalStatus status = p.getApprovalStatus() != null ? p.getApprovalStatus() : ApprovalStatus.APPROVED;
                pickupPoints.add(ApprovedPickupPoint.builder()
                        .route(route)
                        .lat(p.getLat())
                        .lon(p.getLon())
                        .locationName(p.getLocationName().trim())
                        .routeProgressMeters(proj.routeProgressMeters())
                        .pickupAllowed(p.isPickupAllowed())
                        .dropoffAllowed(p.isDropoffAllowed())
                        .approvalStatus(status)
                        .build());
                if (status == ApprovalStatus.APPROVED) {
                    pickupZones.add(ApprovedPickupZone.builder()
                            .route(route)
                            .zoneName(p.getLocationName().trim() + " Pickup Zone")
                            .centerLat(p.getLat())
                            .centerLon(p.getLon())
                            .radiusMeters(120.0)
                            .approvalStatus(ApprovalStatus.APPROVED)
                            .build());
                }
            }
        } else if (route.getPickupPolicy() == PickupPolicy.FLEXIBLE_PICKUP || route.getPickupPolicy() == PickupPolicy.BOTH) {
            // Also register start & stop points as approved pickup points when flexible pickup is enabled without custom points
            pickupPoints.add(ApprovedPickupPoint.builder()
                    .route(route)
                    .lat(route.getStartLat())
                    .lon(route.getStartLon())
                    .locationName(route.getStartName())
                    .routeProgressMeters(0.0)
                    .pickupAllowed(true)
                    .dropoffAllowed(false)
                    .approvalStatus(ApprovalStatus.APPROVED)
                    .build());
            for (RouteStop stop : stops) {
                if (stop.isPickupAllowed()) {
                    pickupPoints.add(ApprovedPickupPoint.builder()
                            .route(route)
                            .lat(stop.getLat())
                            .lon(stop.getLon())
                            .locationName(stop.getStopName())
                            .routeProgressMeters(stop.getRouteProgressMeters())
                            .pickupAllowed(true)
                            .dropoffAllowed(stop.isDropoffAllowed())
                            .approvalStatus(ApprovalStatus.APPROVED)
                            .build());
                }
            }
        }

        if (!pickupPoints.isEmpty()) {
            approvedPickupPointRepository.saveAll(pickupPoints);
        }
        if (!pickupZones.isEmpty()) {
            approvedPickupZoneRepository.saveAll(pickupZones);
        }
    }

    private GeoapifyRouteOptionDto resolveRouteGeometry(RouteSaveRequest request) {
        if (request.getRouteCoordinates() != null
                && !request.getRouteCoordinates().isEmpty()
                && request.getDistanceMeters() != null
                && request.getDistanceMeters() > 0
                && request.getEstimatedDurationSeconds() != null
                && request.getEstimatedDurationSeconds() > 0) {
            return GeoapifyRouteOptionDto.builder()
                    .index(request.getSelectedOptionIndex())
                    .coordinates(request.getRouteCoordinates())
                    .distanceMeters(request.getDistanceMeters())
                    .estimatedDurationSeconds(request.getEstimatedDurationSeconds())
                    .geometryType(request.getRouteCoordinates().size() > 1 ? "MultiLineString" : "LineString")
                    .build();
        }
        List<CoordinateDto> waypoints = buildWaypoints(request.getStart(), request.getStops(), request.getDestination());
        List<GeoapifyRouteOptionDto> options = geoapifyService.calculateRoute(
                waypoints, "drive", request.getSelectedOptionIndex() > 0 && waypoints.size() == 2);
        int idx = Math.min(Math.max(request.getSelectedOptionIndex(), 0), options.size() - 1);
        return options.get(idx);
    }

    private void validateCoordinateDto(CoordinateDto coord, String label) {
        if (coord == null) {
            throw new BadRequestException(label + " coordinates are required.", "INVALID_COORDINATES");
        }
        validateLatLon(coord.getLat(), coord.getLon(), label);
    }

    private void validateLatLon(Double lat, Double lon, String label) {
        if (lat == null || lon == null) {
            throw new BadRequestException(label + " latitude and longitude are required.", "INVALID_COORDINATES");
        }
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) {
            throw new BadRequestException(label + " coordinates must be finite numbers.", "INVALID_COORDINATES");
        }
        if (lat < -90.0 || lat > 90.0) {
            throw new BadRequestException(label + " latitude must be between -90 and 90.", "INVALID_COORDINATES");
        }
        if (lon < -180.0 || lon > 180.0) {
            throw new BadRequestException(label + " longitude must be between -180 and 180.", "INVALID_COORDINATES");
        }
    }

    private List<CoordinateDto> buildWaypoints(
            CoordinateDto start,
            List<RoutePreviewRequest.StopInputDto> stops,
            CoordinateDto destination
    ) {
        List<CoordinateDto> waypoints = new ArrayList<>();
        waypoints.add(start);
        if (stops != null) {
            for (RoutePreviewRequest.StopInputDto stop : stops) {
                waypoints.add(CoordinateDto.builder()
                        .lat(stop.getLat())
                        .lon(stop.getLon())
                        .name(stop.getStopName())
                        .build());
            }
        }
        waypoints.add(destination);
        return waypoints;
    }

    public List<RouteSegment> buildRouteSegments(
            Route route,
            List<List<List<Double>>> lines,
            double reportedDistanceMeters,
            int reportedDurationSeconds
    ) {
        List<GeometryUtils.LatLon> vertices = GeometryUtils.flattenOrderedVertices(lines);
        if (vertices.size() < 2) {
            throw new BadRequestException("Route geometry must have at least 2 vertices", "INVALID_ROUTE_GEOMETRY");
        }

        double[] rawLengths = new double[vertices.size() - 1];
        double rawTotal = 0.0;
        for (int i = 0; i < vertices.size() - 1; i++) {
            double len = GeometryUtils.haversineMeters(
                    vertices.get(i).lat(), vertices.get(i).lon(),
                    vertices.get(i + 1).lat(), vertices.get(i + 1).lon());
            rawLengths[i] = Math.max(len, 0.1);
            rawTotal += rawLengths[i];
        }

        double scale = (reportedDistanceMeters > 0 && rawTotal > 0) ? (reportedDistanceMeters / rawTotal) : 1.0;
        double totalDist = rawTotal * scale;
        double totalDuration = Math.max(reportedDurationSeconds, 1);

        List<RouteSegment> segments = new ArrayList<>(rawLengths.length);
        double cumulative = 0.0;
        for (int i = 0; i < rawLengths.length; i++) {
            double segDist = rawLengths[i] * scale;
            double segDur = (segDist / totalDist) * totalDuration;
            GeometryUtils.LatLon a = vertices.get(i);
            GeometryUtils.LatLon b = vertices.get(i + 1);

            segments.add(RouteSegment.builder()
                    .route(route)
                    .segmentOrder(i)
                    .startLat(a.lat())
                    .startLon(a.lon())
                    .endLat(b.lat())
                    .endLon(b.lon())
                    .distanceMeters(segDist)
                    .cumulativeStartDistance(cumulative)
                    .cumulativeEndDistance(cumulative + segDist)
                    .estimatedDurationSeconds(segDur)
                    .build());
            cumulative += segDist;
        }
        return segments;
    }

    private void saveRouteSegmentsFast(UUID routeId, List<RouteSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            return;
        }
        if (jdbcTemplate == null) {
            routeSegmentRepository.saveAll(segments);
            return;
        }
        final int batchSize = 200;
        String routeIdStr = routeId.toString();
        for (int start = 0; start < segments.size(); start += batchSize) {
            int end = Math.min(segments.size(), start + batchSize);
            List<RouteSegment> chunk = segments.subList(start, end);
            StringBuilder sql = new StringBuilder(
                    "INSERT INTO route_segments "
                            + "(id, route_id, segment_order, start_lat, start_lon, end_lat, end_lon, "
                            + "distance_meters, cumulative_start_distance, cumulative_end_distance, estimated_duration_seconds) VALUES ");
            Object[] params = new Object[chunk.size() * 11];
            int idx = 0;
            for (int i = 0; i < chunk.size(); i++) {
                RouteSegment seg = chunk.get(i);
                if (seg.getId() == null) {
                    seg.setId(UUID.randomUUID());
                }
                if (i > 0) {
                    sql.append(',');
                }
                sql.append("(?,?,?,?,?,?,?,?,?,?,?)");
                params[idx++] = seg.getId().toString();
                params[idx++] = routeIdStr;
                params[idx++] = seg.getSegmentOrder();
                params[idx++] = seg.getStartLat();
                params[idx++] = seg.getStartLon();
                params[idx++] = seg.getEndLat();
                params[idx++] = seg.getEndLon();
                params[idx++] = seg.getDistanceMeters();
                params[idx++] = seg.getCumulativeStartDistance();
                params[idx++] = seg.getCumulativeEndDistance();
                params[idx++] = seg.getEstimatedDurationSeconds();
            }
            jdbcTemplate.update(sql.toString(), params);
        }
    }

    public ProjectionResult projectSequentially(double lat, double lon, List<RouteSegment> segments, int startSegmentIndex) {
        int bestIdx = Math.max(0, startSegmentIndex);
        double bestDist = Double.MAX_VALUE;
        double bestProgress = 0.0;

        for (int i = Math.max(0, startSegmentIndex); i < segments.size(); i++) {
            RouteSegment seg = segments.get(i);
            double[] proj = GeometryUtils.projectPointOntoSegment(
                    lat, lon, seg.getStartLat(), seg.getStartLon(), seg.getEndLat(), seg.getEndLon());
            double dist = proj[1];
            if (dist < bestDist) {
                bestDist = dist;
                bestIdx = i;
                bestProgress = seg.getCumulativeStartDistance() + proj[0] * seg.getDistanceMeters();
            }
        }
        return new ProjectionResult(bestIdx, bestDist, bestProgress);
    }

    public RouteResponse toRouteResponse(Route route) {
        List<RouteStopDto> stopDtos = routeStopRepository.findByRouteIdOrderByStopOrderAsc(route.getId()).stream()
                .map(s -> RouteStopDto.builder()
                        .id(s.getId())
                        .stopName(s.getStopName())
                        .lat(s.getLat())
                        .lon(s.getLon())
                        .stopOrder(s.getStopOrder())
                        .routeProgressMeters(s.getRouteProgressMeters())
                        .pickupAllowed(s.isPickupAllowed())
                        .dropoffAllowed(s.isDropoffAllowed())
                        .estimatedStopDurationSeconds(s.getEstimatedStopDurationSeconds())
                        .build())
                .toList();

        List<ApprovedPickupPointDto> pickupDtos = approvedPickupPointRepository
                .findByRouteIdOrderByRouteProgressMetersAsc(route.getId()).stream()
                .map(p -> ApprovedPickupPointDto.builder()
                        .id(p.getId())
                        .locationName(p.getLocationName())
                        .lat(p.getLat())
                        .lon(p.getLon())
                        .routeProgressMeters(p.getRouteProgressMeters())
                        .pickupAllowed(p.isPickupAllowed())
                        .dropoffAllowed(p.isDropoffAllowed())
                        .approvalStatus(p.getApprovalStatus())
                        .build())
                .toList();

        List<List<List<Double>>> lineCoordinates = GeometryUtils.deserializeLines(route.getRouteGeometry());

        return RouteResponse.builder()
                .id(route.getId())
                .driverId(route.getDriver().getId())
                .routeName(route.getRouteName())
                .startName(route.getStartName())
                .startLat(route.getStartLat())
                .startLon(route.getStartLon())
                .destinationName(route.getDestinationName())
                .destinationLat(route.getDestLat())
                .destinationLon(route.getDestLon())
                .distanceMeters(route.getDistanceMeters())
                .estimatedDurationSeconds(route.getEstimatedDurationSeconds())
                .pickupPolicy(route.getPickupPolicy())
                .confirmed(route.isConfirmed())
                .routeVersion(route.getRouteVersion())
                .geometryType(GeometryUtils.detectGeometryType(lineCoordinates))
                .coordinates(lineCoordinates)
                .stops(stopDtos)
                .approvedPickupPoints(pickupDtos)
                .createdAt(route.getCreatedAt())
                .updatedAt(route.getUpdatedAt())
                .build();
    }

    public record ProjectionResult(int segmentIndex, double distanceMeters, double routeProgressMeters) {}
}
