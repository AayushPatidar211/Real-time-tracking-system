package com.transport.util;

import org.locationtech.jts.geom.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Geospatial helper utilities for WGS84 (SRID 4326) JTS geometries and meter-accurate Haversine/projection math.
 */
public final class GeometryUtils {

    public static final int SRID_WGS84 = 4326;
    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), SRID_WGS84);

    private GeometryUtils() {}

    public static GeometryFactory factory() {
        return GEOMETRY_FACTORY;
    }

    public static boolean isValidCoordinate(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon)
                && !Double.isInfinite(lat) && !Double.isInfinite(lon)
                && lat >= -90.0 && lat <= 90.0
                && lon >= -180.0 && lon <= 180.0
                && !(Math.abs(lat) < 1e-9 && Math.abs(lon) < 1e-9);
    }

    public static Point createPoint(double lat, double lon) {
        if (!isValidCoordinate(lat, lon)) {
            throw new IllegalArgumentException("Invalid GPS coordinates: lat=" + lat + ", lon=" + lon);
        }
        Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(lon, lat));
        point.setSRID(SRID_WGS84);
        return point;
    }

    public static LineString createLineStringFromLonLat(List<List<Double>> lonLatCoords) {
        if (lonLatCoords == null || lonLatCoords.size() < 2) {
            throw new IllegalArgumentException("LineString requires at least 2 coordinates");
        }
        Coordinate[] coords = new Coordinate[lonLatCoords.size()];
        for (int i = 0; i < lonLatCoords.size(); i++) {
            List<Double> pt = lonLatCoords.get(i);
            coords[i] = new Coordinate(pt.get(0), pt.get(1));
        }
        LineString ls = GEOMETRY_FACTORY.createLineString(coords);
        ls.setSRID(SRID_WGS84);
        return ls;
    }

    public static MultiLineString createMultiLineStringFromLonLat(List<List<List<Double>>> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("MultiLineString requires at least 1 line");
        }
        LineString[] lineStrings = new LineString[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            lineStrings[i] = createLineStringFromLonLat(lines.get(i));
        }
        MultiLineString mls = GEOMETRY_FACTORY.createMultiLineString(lineStrings);
        mls.setSRID(SRID_WGS84);
        return mls;
    }

    public static Polygon createBufferCirclePolygon(double lat, double lon, double radiusMeters, int numPoints) {
        Coordinate[] coords = new Coordinate[numPoints + 1];
        double latRad = Math.toRadians(lat);
        double dLat = radiusMeters / EARTH_RADIUS_METERS;
        double dLon = dLat / Math.max(Math.cos(latRad), 0.01);
        for (int i = 0; i < numPoints; i++) {
            double theta = 2.0 * Math.PI * i / numPoints;
            double pLat = lat + Math.toDegrees(dLat * Math.sin(theta));
            double pLon = lon + Math.toDegrees(dLon * Math.cos(theta));
            coords[i] = new Coordinate(pLon, pLat);
        }
        coords[numPoints] = coords[0];
        Polygon polygon = GEOMETRY_FACTORY.createPolygon(coords);
        polygon.setSRID(SRID_WGS84);
        return polygon;
    }

    /**
     * Converts a JTS LineString or MultiLineString into ordered segments of [lon, lat] points,
     * preserving traversal order.
     */
    public static List<List<List<Double>>> extractOrderedLineCoordinates(Geometry geometry) {
        List<List<List<Double>>> lines = new ArrayList<>();
        if (geometry instanceof LineString ls) {
            lines.add(coordsToList(ls.getCoordinates()));
        } else if (geometry instanceof MultiLineString mls) {
            for (int i = 0; i < mls.getNumGeometries(); i++) {
                LineString ls = (LineString) mls.getGeometryN(i);
                lines.add(coordsToList(ls.getCoordinates()));
            }
        }
        return lines;
    }

    /**
     * Flattens ordered coordinates of a LineString or MultiLineString into a single ordered vertex sequence.
     */
    public static List<Coordinate> flattenOrderedVertices(Geometry geometry) {
        List<Coordinate> vertices = new ArrayList<>();
        if (geometry instanceof LineString ls) {
            for (Coordinate c : ls.getCoordinates()) {
                vertices.add(c);
            }
        } else if (geometry instanceof MultiLineString mls) {
            for (int i = 0; i < mls.getNumGeometries(); i++) {
                LineString ls = (LineString) mls.getGeometryN(i);
                Coordinate[] coords = ls.getCoordinates();
                for (int j = 0; j < coords.length; j++) {
                    if (!vertices.isEmpty() && j == 0 && vertices.get(vertices.size() - 1).equals2D(coords[j], 1e-7)) {
                        continue;
                    }
                    vertices.add(coords[j]);
                }
            }
        }
        return vertices;
    }

    private static List<List<Double>> coordsToList(Coordinate[] coords) {
        List<List<Double>> list = new ArrayList<>(coords.length);
        for (Coordinate c : coords) {
            list.add(List.of(c.x, c.y));
        }
        return list;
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

    public static double lineLengthMeters(LineString ls) {
        Coordinate[] coords = ls.getCoordinates();
        double total = 0.0;
        for (int i = 1; i < coords.length; i++) {
            total += haversineMeters(coords[i - 1].y, coords[i - 1].x, coords[i].y, coords[i].x);
        }
        return total;
    }

    /**
     * Returns a copy of the JTS geometry with X and Y ordinates swapped and SRID preserved.
     * Used to bridge JTS (lon, lat) and MySQL 8 SRID 4326 (lat, lon) internal axis order.
     */
    @SuppressWarnings("unchecked")
    public static <G extends Geometry> G swapXY(G geometry) {
        if (geometry == null) {
            return null;
        }
        Geometry copy = geometry.copy();
        copy.apply(new CoordinateSequenceFilter() {
            @Override
            public void filter(CoordinateSequence seq, int i) {
                double x = seq.getX(i);
                double y = seq.getY(i);
                seq.setOrdinate(i, CoordinateSequence.X, y);
                seq.setOrdinate(i, CoordinateSequence.Y, x);
            }

            @Override
            public boolean isDone() {
                return false;
            }

            @Override
            public boolean isGeometryChanged() {
                return true;
            }
        });
        copy.setSRID(geometry.getSRID());
        return (G) copy;
    }

    /**
     * Builds a WGS84 bounding-box POLYGON WKT in (lon lat) order for MySQL 8 SPATIAL INDEX MBRIntersects pre-filtering.
     */
    public static String buildBoundingBoxWkt(double lat, double lon, double radiusMeters) {
        double dLat = Math.toDegrees(radiusMeters / EARTH_RADIUS_METERS);
        double dLon = dLat / Math.max(Math.cos(Math.toRadians(lat)), 0.01);
        double minLat = Math.max(-89.9, lat - dLat);
        double maxLat = Math.min(89.9, lat + dLat);
        double minLon = Math.max(-179.9, lon - dLon);
        double maxLon = Math.min(179.9, lon + dLon);
        return String.format(java.util.Locale.US,
                "POLYGON((%.6f %.6f, %.6f %.6f, %.6f %.6f, %.6f %.6f, %.6f %.6f))",
                minLon, minLat,
                maxLon, minLat,
                maxLon, maxLat,
                minLon, maxLat,
                minLon, minLat);
    }
}
