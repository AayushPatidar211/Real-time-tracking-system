package com.transport.util;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java geospatial and polyline utilities using WGS84 lat/lon coordinates and meter-accurate Haversine/projection math.
 */
public final class GeometryUtils {

    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<List<List<Double>>>> LINES_TYPE = new TypeReference<>() {};

    private GeometryUtils() {}

    public static boolean isValidCoordinate(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon)
                && !Double.isInfinite(lat) && !Double.isInfinite(lon)
                && lat >= -90.0 && lat <= 90.0
                && lon >= -180.0 && lon <= 180.0
                && !(Math.abs(lat) < 1e-9 && Math.abs(lon) < 1e-9);
    }

    public static String serializeLines(List<List<List<Double>>> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Route coordinates are required");
        }
        try {
            return JSON_MAPPER.writeValueAsString(lines);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize route geometry coordinates", ex);
        }
    }

    public static List<List<List<Double>>> deserializeLines(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<List<List<Double>>> parsed = JSON_MAPPER.readValue(json, LINES_TYPE);
            return parsed != null ? parsed : List.of();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse persisted route geometry coordinates", ex);
        }
    }

    public static String detectGeometryType(List<List<List<Double>>> lines) {
        return (lines != null && lines.size() > 1) ? "MultiLineString" : "LineString";
    }

    /**
     * Flattens ordered [lon, lat] coordinates across single or multi-line segments into a sequence of {@link LatLon}.
     */
    public static List<LatLon> flattenOrderedVertices(List<List<List<Double>>> lines) {
        List<LatLon> vertices = new ArrayList<>();
        if (lines == null) {
            return vertices;
        }
        for (List<List<Double>> line : lines) {
            if (line == null) continue;
            for (int j = 0; j < line.size(); j++) {
                List<Double> coord = line.get(j);
                if (coord == null || coord.size() < 2) continue;
                LatLon pt = new LatLon(coord.get(1), coord.get(0));
                if (!vertices.isEmpty() && j == 0) {
                    LatLon prev = vertices.get(vertices.size() - 1);
                    if (Math.abs(prev.lat() - pt.lat()) < 1e-7 && Math.abs(prev.lon() - pt.lon()) < 1e-7) {
                        continue;
                    }
                }
                vertices.add(pt);
            }
        }
        return vertices;
    }

    public static boolean polylineWithinRadius(
            List<List<List<Double>>> lines,
            double targetLat,
            double targetLon,
            double radiusMeters
    ) {
        List<LatLon> vertices = flattenOrderedVertices(lines);
        if (vertices.size() < 2) {
            if (vertices.size() == 1) {
                LatLon p = vertices.get(0);
                return haversineMeters(targetLat, targetLon, p.lat(), p.lon()) <= radiusMeters;
            }
            return false;
        }
        // Loose degree bounding pad before computing metric segment projections
        double padLatDeg = Math.toDegrees(radiusMeters / EARTH_RADIUS_METERS) + 0.005;
        double cosLat = Math.max(Math.cos(Math.toRadians(targetLat)), 0.01);
        double padLonDeg = padLatDeg / cosLat;

        for (int i = 0; i < vertices.size() - 1; i++) {
            LatLon a = vertices.get(i);
            LatLon b = vertices.get(i + 1);
            double minLat = Math.min(a.lat(), b.lat()) - padLatDeg;
            double maxLat = Math.max(a.lat(), b.lat()) + padLatDeg;
            double minLon = Math.min(a.lon(), b.lon()) - padLonDeg;
            double maxLon = Math.max(a.lon(), b.lon()) + padLonDeg;
            if (targetLat < minLat || targetLat > maxLat || targetLon < minLon || targetLon > maxLon) {
                continue;
            }
            double[] proj = projectPointOntoSegment(targetLat, targetLon, a.lat(), a.lon(), b.lat(), b.lon());
            if (proj[1] <= radiusMeters) {
                return true;
            }
        }
        return false;
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(rLat1) * Math.cos(rLat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    public static double bearingDegrees(double lat1, double lon1, double lat2, double lon2) {
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double dLon = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dLon) * Math.cos(rLat2);
        double x = Math.cos(rLat1) * Math.sin(rLat2) - Math.sin(rLat1) * Math.cos(rLat2) * Math.cos(dLon);
        double bearing = Math.toDegrees(Math.atan2(y, x));
        return (bearing + 360.0) % 360.0;
    }

    public static double angularDifferenceDegrees(double angle1, double angle2) {
        double diff = Math.abs(angle1 - angle2) % 360.0;
        return diff > 180.0 ? 360.0 - diff : diff;
    }

    /**
     * Projects a point (lat, lon) onto segment (aLat, aLon) -> (bLat, bLon) using local equirectangular metric space.
     * Returns [fraction (0..1), perpendicularDistanceMeters, segmentLengthMeters, segmentBearingDegrees].
     */
    public static double[] projectPointOntoSegment(
            double pLat, double pLon,
            double aLat, double aLon,
            double bLat, double bLon
    ) {
        double refLatRad = Math.toRadians((aLat + bLat) / 2.0);
        double metersPerDegLat = 111132.92;
        double metersPerDegLon = 111412.84 * Math.cos(refLatRad);

        double ax = 0.0;
        double ay = 0.0;
        double bx = (bLon - aLon) * metersPerDegLon;
        double by = (bLat - aLat) * metersPerDegLat;
        double px = (pLon - aLon) * metersPerDegLon;
        double py = (pLat - aLat) * metersPerDegLat;

        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;
        double segLen = Math.sqrt(lenSq);

        double t;
        if (lenSq < 1e-9) {
            t = 0.0;
        } else {
            t = ((px - ax) * dx + (py - ay) * dy) / lenSq;
            t = Math.max(0.0, Math.min(1.0, t));
        }

        double projX = ax + t * dx;
        double projY = ay + t * dy;
        double distMeters = Math.hypot(px - projX, py - projY);
        double bearing = segLen < 0.5 ? 0.0 : bearingDegrees(aLat, aLon, bLat, bLon);
        return new double[]{t, distMeters, segLen, bearing};
    }

    public record LatLon(double lat, double lon) {}
}
