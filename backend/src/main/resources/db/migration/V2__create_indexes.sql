-- MySQL 8 Spatial R-Tree Indexes (on NOT NULL SRID 4326 geometry columns)
CREATE SPATIAL INDEX idx_routes_geometry_spatial ON routes (route_geometry);
CREATE SPATIAL INDEX idx_routes_start_spatial ON routes (start_location);
CREATE SPATIAL INDEX idx_routes_dest_spatial ON routes (destination_location);
CREATE SPATIAL INDEX idx_route_stops_location_spatial ON route_stops (location);
CREATE SPATIAL INDEX idx_route_segments_geometry_spatial ON route_segments (segment_geometry);
CREATE SPATIAL INDEX idx_approved_pickup_points_spatial ON approved_pickup_points (location);
CREATE SPATIAL INDEX idx_approved_pickup_zones_spatial ON approved_pickup_zones (zone_geometry);
CREATE SPATIAL INDEX idx_trips_route_snapshot_spatial ON trips (confirmed_route_snapshot);
CREATE SPATIAL INDEX idx_location_history_location_spatial ON location_history (location);

-- Relational B-Tree Indexes
CREATE INDEX idx_route_stops_route_order ON route_stops (route_id, stop_order);
CREATE INDEX idx_route_segments_route_order ON route_segments (route_id, segment_order);

CREATE INDEX idx_trips_status ON trips (status);
CREATE INDEX idx_trips_driver_status ON trips (driver_id, status);
CREATE INDEX idx_trips_bus_status ON trips (bus_id, status);
CREATE INDEX idx_trips_tracking_status ON trips (tracking_status);
CREATE INDEX idx_trips_last_updated_at ON trips (last_updated_at);

CREATE INDEX idx_tracking_history_passenger_status ON passenger_tracking_history (passenger_id, status);

CREATE INDEX idx_pickup_requests_trip_status ON pickup_requests (trip_id, status);
CREATE INDEX idx_pickup_requests_passenger ON pickup_requests (passenger_id, requested_at);
CREATE INDEX idx_pickup_requests_driver ON pickup_requests (driver_id, status, requested_at);

CREATE INDEX idx_location_history_trip_recorded ON location_history (trip_id, recorded_at);
CREATE INDEX idx_refresh_sessions_token_hash ON refresh_sessions (refresh_token_hash);
