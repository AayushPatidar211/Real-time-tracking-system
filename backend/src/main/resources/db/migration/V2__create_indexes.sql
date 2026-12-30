-- Standard B-Tree Coordinate & Relational Indexes (TiDB Cloud & MySQL 8 compatible)
CREATE INDEX idx_routes_start_lat_lon ON routes (start_lat, start_lon);
CREATE INDEX idx_routes_dest_lat_lon ON routes (dest_lat, dest_lon);
CREATE INDEX idx_route_stops_lat_lon ON route_stops (lat, lon);
CREATE INDEX idx_approved_pickup_points_lat_lon ON approved_pickup_points (lat, lon);
CREATE INDEX idx_approved_pickup_zones_center ON approved_pickup_zones (center_lat, center_lon);
CREATE INDEX idx_trips_status_location ON trips (status, latest_lat, latest_lon);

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
