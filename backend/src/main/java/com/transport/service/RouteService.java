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
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        Geometry geometry = toJtsGeometry(primary.getCoordinates());
        List<RouteSegment> tempSegments = buildRouteSegments(null, geometry, primary.getDistanceMeters(), primary.getEstimatedDurationSeconds());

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
        Geometry routeGeom = toJtsGeometry(resolvedOption.getCoordinates());

        String routeName = (request.getRouteName() != null && !request.getRouteName().isBlank())
                ? request.getRouteName().trim()
                : request.getStartName().trim() + " → " + request.getDestinationName().trim();

        Route route = Route.builder()
                .driver(driver)
                .routeName(routeName)
                .startName(request.getStartName().trim())
                .startLocation(GeometryUtils.createPoint(request.getStart().getLat(), request.getStart().getLon()))
                .destinationName(request.getDestinationName().trim())
                .destinationLocation(GeometryUtils.createPoint(request.getDestination().getLat(), request.getDestination().getLon()))
                .routeGeometry(routeGeom)
                .distanceMeters(resolvedOption.getDistanceMeters())
                .estimatedDurationSeconds(resolvedOption.getEstimatedDurationSeconds())
                .pickupPolicy(request.getPickupPolicy())
                .confirmed(request.isConfirmed())
                .routeVersion(1)
                .build();

        route = routeRepository.save(route);
        rebuildDerivedRouteData(route, request);
        return toRouteResponse(route);
    }

    @Transactional(readOnly = true)
    public List<RouteResponse> getMyRoutes(UUID driverId) {
        return routeRepository.findByDriverIdOrderByCreatedAtDesc(driverId).stream()
                .map(this::toRouteResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RouteResponse getRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverId(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        return toRouteResponse(route);
    }

    @Transactional
    public RouteResponse updateRoute(UUID driverId, UUID routeId, RouteSaveRequest request) {
        Route route = routeRepository.findByIdAndDriverId(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));

        boolean activeTripOnRoute = tripRepository.findAllByStatusWithDetails(TripStatus.ACTIVE).stream()
                .anyMatch(t -> t.getRoute().getId().equals(routeId));
        if (activeTripOnRoute) {
            throw new ConflictException(
                    "Use the active trip route-update flow while a trip is active on this route.",
                    "ROUTE_IN_ACTIVE_TRIP");
        }

        return toRouteResponse(applyRouteChanges(route, request));
    }

    @Transactional
    public RouteResponse confirmRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverId(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        route.setConfirmed(true);
        route = routeRepository.save(route);
        return toRouteResponse(route);
    }

    @Transactional
    public void deleteRoute(UUID driverId, UUID routeId) {
        Route route = routeRepository.findByIdAndDriverId(routeId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found", "ROUTE_NOT_FOUND"));
        boolean activeTripOnRoute = tripRepository.findAllByStatusWithDetails(TripStatus.ACTIVE).stream()
                .anyMatch(t -> t.getRoute().getId().equals(routeId));
        if (activeTripOnRoute) {
            throw new ConflictException("Cannot delete a route while a trip is active.", "ROUTE_IN_ACTIVE_TRIP");
        }
        routeRepository.delete(route);
    }

    @Transactional
    public Route applyRouteChanges(Route route, RouteSaveRequest request) {
        GeoapifyRouteOptionDto resolvedOption = resolveRouteGeometry(request);
        Geometry routeGeom = toJtsGeometry(resolvedOption.getCoordinates());

        String routeName = (request.getRouteName() != null && !request.getRouteName().isBlank())
                ? request.getRouteName().trim()
                : request.getStartName().trim() + " → " + request.getDestinationName().trim();

        route.setRouteName(routeName);
        route.setStartName(request.getStartName().trim());
        route.setStartLocation(GeometryUtils.createPoint(request.getStart().getLat(), request.getStart().getLon()));
        route.setDestinationName(request.getDestinationName().trim());
        route.setDestinationLocation(GeometryUtils.createPoint(request.getDestination().getLat(), request.getDestination().getLon()));
        route.setRouteGeometry(routeGeom);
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
        List<RouteSegment> segments = buildRouteSegments(
                route, route.getRouteGeometry(), route.getDistanceMeters(), route.getEstimatedDurationSeconds());
        routeSegmentRepository.saveAll(segments);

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
                        .location(GeometryUtils.createPoint(s.getLat(), s.getLon()))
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
                Point pt = GeometryUtils.createPoint(p.getLat(), p.getLon());
                ApprovalStatus status = p.getApprovalStatus() != null ? p.getApprovalStatus() : ApprovalStatus.APPROVED;
                pickupPoints.add(ApprovedPickupPoint.builder()
                        .route(route)
                        .location(pt)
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
                            .zoneGeometry(GeometryUtils.createBufferCirclePolygon(p.getLat(), p.getLon(), 120.0, 16))
                            .approvalStatus(ApprovalStatus.APPROVED)
                            .build());
                }
            }
        } else if (route.getPickupPolicy() == PickupPolicy.FLEXIBLE_PICKUP || route.getPickupPolicy() == PickupPolicy.BOTH) {
            // Also register start & stop points as approved pickup points when flexible pickup is enabled without custom points
            pickupPoints.add(ApprovedPickupPoint.builder()
                    .route(route)
                    .location(route.getStartLocation())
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
                            .location(stop.getLocation())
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

    public Geometry toJtsGeometry(List<List<List<Double>>> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new BadRequestException("Route geometry coordinates are required", "INVALID_ROUTE_GEOMETRY");
        }
        if (lines.size() == 1) {
            return GeometryUtils.createLineStringFromLonLat(lines.get(0));
        }
        return GeometryUtils.createMultiLineStringFromLonLat(lines);
    }

    public List<RouteSegment> buildRouteSegments(
            Route route,
            Geometry geometry,
            double reportedDistanceMeters,
            int reportedDurationSeconds
    ) {
        List<Coordinate> vertices = GeometryUtils.flattenOrderedVertices(geometry);
        if (vertices.size() < 2) {
            throw new BadRequestException("Route geometry must have at least 2 vertices", "INVALID_ROUTE_GEOMETRY");
        }

        double[] rawLengths = new double[vertices.size() - 1];
        double rawTotal = 0.0;
        for (int i = 0; i < vertices.size() - 1; i++) {
            double len = GeometryUtils.haversineMeters(
                    vertices.get(i).y, vertices.get(i).x,
                    vertices.get(i + 1).y, vertices.get(i + 1).x);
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
            Coordinate a = vertices.get(i);
            Coordinate b = vertices.get(i + 1);
            LineString ls = GeometryUtils.factory().createLineString(new Coordinate[]{a, b});
            ls.setSRID(GeometryUtils.SRID_WGS84);

            segments.add(RouteSegment.builder()
                    .route(route)
                    .segmentOrder(i)
                    .segmentGeometry(ls)
                    .distanceMeters(segDist)
                    .cumulativeStartDistance(cumulative)
                    .cumulativeEndDistance(cumulative + segDist)
                    .estimatedDurationSeconds(segDur)
                    .build());
            cumulative += segDist;
        }
        return segments;
    }

    public ProjectionResult projectSequentially(double lat, double lon, List<RouteSegment> segments, int startSegmentIndex) {
        int bestIdx = Math.max(0, startSegmentIndex);
        double bestDist = Double.MAX_VALUE;
        double bestProgress = 0.0;

        for (int i = Math.max(0, startSegmentIndex); i < segments.size(); i++) {
            RouteSegment seg = segments.get(i);
            Coordinate[] coords = seg.getSegmentGeometry().getCoordinates();
            double[] proj = GeometryUtils.projectPointOntoSegment(
                    lat, lon, coords[0].y, coords[0].x, coords[1].y, coords[1].x);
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
                        .lat(s.getLocation().getY())
                        .lon(s.getLocation().getX())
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
                        .lat(p.getLocation().getY())
                        .lon(p.getLocation().getX())
                        .routeProgressMeters(p.getRouteProgressMeters())
                        .pickupAllowed(p.isPickupAllowed())
                        .dropoffAllowed(p.isDropoffAllowed())
                        .approvalStatus(p.getApprovalStatus())
                        .build())
                .toList();

        return RouteResponse.builder()
                .id(route.getId())
                .driverId(route.getDriver().getId())
                .routeName(route.getRouteName())
                .startName(route.getStartName())
                .startLat(route.getStartLocation().getY())
                .startLon(route.getStartLocation().getX())
                .destinationName(route.getDestinationName())
                .destinationLat(route.getDestinationLocation().getY())
                .destinationLon(route.getDestinationLocation().getX())
                .distanceMeters(route.getDistanceMeters())
                .estimatedDurationSeconds(route.getEstimatedDurationSeconds())
                .pickupPolicy(route.getPickupPolicy())
                .confirmed(route.isConfirmed())
                .routeVersion(route.getRouteVersion())
                .geometryType(route.getRouteGeometry().getGeometryType())
                .coordinates(GeometryUtils.extractOrderedLineCoordinates(route.getRouteGeometry()))
                .stops(stopDtos)
                .approvedPickupPoints(pickupDtos)
                .createdAt(route.getCreatedAt())
                .updatedAt(route.getUpdatedAt())
                .build();
    }

    public record ProjectionResult(int segmentIndex, double distanceMeters, double routeProgressMeters) {}
}
