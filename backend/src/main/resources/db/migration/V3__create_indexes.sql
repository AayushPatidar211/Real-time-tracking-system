-- Spatial GiST indexes
CREATE INDEX idx_routes_geometry_gist ON routes USING GIST (route_geometry);
CREATE INDEX idx_routes_start_gist ON routes USING GIST (start_location);
CREATE INDEX idx_routes_dest_gist ON routes USING GIST (destination_location);
CREATE INDEX idx_route_stops_location_gist ON route_stops USING GIST (location);
CREATE INDEX idx_route_segments_geometry_gist ON route_segments USING GIST (segment_geometry);
CREATE INDEX idx_approved_pickup_points_gist ON approved_pickup_points USING GIST (location);
CREATE INDEX idx_approved_pickup_zones_gist ON approved_pickup_zones USING GIST (zone_geometry);
CREATE INDEX idx_trips_route_snapshot_gist ON trips USING GIST (confirmed_route_snapshot);
CREATE INDEX idx_trips_latest_location_gist ON trips USING GIST (latest_location);
CREATE INDEX idx_location_history_location_gist ON location_history USING GIST (location);

-- Relational indexes
CREATE INDEX idx_buses_driver_id ON buses (driver_id);
CREATE INDEX idx_routes_driver_id ON routes (driver_id);
CREATE INDEX idx_route_stops_route_order ON route_stops (route_id, stop_order);
CREATE INDEX idx_route_segments_route_order ON route_segments (route_id, segment_order);
CREATE INDEX idx_approved_pickup_points_route ON approved_pickup_points (route_id);
CREATE INDEX idx_approved_pickup_zones_route ON approved_pickup_zones (route_id);

CREATE INDEX idx_trips_status ON trips (status);
CREATE INDEX idx_trips_driver_status ON trips (driver_id, status);
CREATE INDEX idx_trips_bus_status ON trips (bus_id, status);
CREATE INDEX idx_trips_tracking_status ON trips (tracking_status);
CREATE INDEX idx_trips_last_updated_at ON trips (last_updated_at);

CREATE INDEX idx_tracking_history_passenger_status ON passenger_tracking_history (passenger_id, status);
CREATE INDEX idx_tracking_history_trip_id ON passenger_tracking_history (trip_id);

CREATE INDEX idx_pickup_requests_trip_status ON pickup_requests (trip_id, status);
CREATE INDEX idx_pickup_requests_passenger ON pickup_requests (passenger_id, requested_at DESC);
CREATE INDEX idx_pickup_requests_driver ON pickup_requests (driver_id, status, requested_at DESC);

CREATE INDEX idx_location_history_trip_recorded ON location_history (trip_id, recorded_at DESC);
CREATE INDEX idx_refresh_sessions_user ON refresh_sessions (user_id);
CREATE INDEX idx_refresh_sessions_token_hash ON refresh_sessions (refresh_token_hash);
