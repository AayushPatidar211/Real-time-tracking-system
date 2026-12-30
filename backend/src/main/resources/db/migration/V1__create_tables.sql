CREATE TABLE users (
    id CHAR(36) NOT NULL PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    mobile_verified BOOLEAN NOT NULL DEFAULT FALSE,
    verification_status VARCHAR(40) NOT NULL DEFAULT 'UNVERIFIED',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE buses (
    id CHAR(36) NOT NULL PRIMARY KEY,
    driver_id CHAR(36) NOT NULL,
    bus_name VARCHAR(120) NOT NULL,
    registration_number VARCHAR(30) NOT NULL,
    ownership_verification_status VARCHAR(40) NOT NULL DEFAULT 'UNVERIFIED',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_buses_driver FOREIGN KEY (driver_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE routes (
    id CHAR(36) NOT NULL PRIMARY KEY,
    driver_id CHAR(36) NOT NULL,
    route_name VARCHAR(160),
    start_name VARCHAR(255) NOT NULL,
    start_lat DOUBLE NOT NULL,
    start_lon DOUBLE NOT NULL,
    destination_name VARCHAR(255) NOT NULL,
    dest_lat DOUBLE NOT NULL,
    dest_lon DOUBLE NOT NULL,
    route_geometry LONGTEXT NOT NULL,
    distance_meters DOUBLE NOT NULL,
    estimated_duration_seconds INT NOT NULL,
    pickup_policy VARCHAR(30) NOT NULL,
    confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    route_version INT NOT NULL DEFAULT 1,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_routes_driver FOREIGN KEY (driver_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE route_stops (
    id CHAR(36) NOT NULL PRIMARY KEY,
    route_id CHAR(36) NOT NULL,
    stop_name VARCHAR(255) NOT NULL,
    lat DOUBLE NOT NULL,
    lon DOUBLE NOT NULL,
    stop_order INT NOT NULL,
    route_progress_meters DOUBLE NOT NULL,
    pickup_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    dropoff_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    estimated_stop_duration_seconds INT NOT NULL DEFAULT 60,
    CONSTRAINT fk_route_stops_route FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE route_segments (
    id CHAR(36) NOT NULL PRIMARY KEY,
    route_id CHAR(36) NOT NULL,
    segment_order INT NOT NULL,
    start_lat DOUBLE NOT NULL,
    start_lon DOUBLE NOT NULL,
    end_lat DOUBLE NOT NULL,
    end_lon DOUBLE NOT NULL,
    distance_meters DOUBLE NOT NULL,
    cumulative_start_distance DOUBLE NOT NULL,
    cumulative_end_distance DOUBLE NOT NULL,
    estimated_duration_seconds DOUBLE NOT NULL,
    CONSTRAINT fk_route_segments_route FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE approved_pickup_points (
    id CHAR(36) NOT NULL PRIMARY KEY,
    route_id CHAR(36) NOT NULL,
    lat DOUBLE NOT NULL,
    lon DOUBLE NOT NULL,
    location_name VARCHAR(255) NOT NULL,
    route_progress_meters DOUBLE NOT NULL,
    pickup_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    dropoff_allowed BOOLEAN NOT NULL DEFAULT FALSE,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED',
    CONSTRAINT fk_approved_points_route FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE approved_pickup_zones (
    id CHAR(36) NOT NULL PRIMARY KEY,
    route_id CHAR(36) NOT NULL,
    center_lat DOUBLE NOT NULL,
    center_lon DOUBLE NOT NULL,
    radius_meters DOUBLE NOT NULL DEFAULT 120.0,
    zone_name VARCHAR(255) NOT NULL,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED',
    CONSTRAINT fk_approved_zones_route FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE trips (
    id CHAR(36) NOT NULL PRIMARY KEY,
    driver_id CHAR(36) NOT NULL,
    bus_id CHAR(36) NOT NULL,
    route_id CHAR(36) NOT NULL,
    confirmed_route_snapshot LONGTEXT NOT NULL,
    route_version INT NOT NULL,
    status VARCHAR(30) NOT NULL,
    tracking_status VARCHAR(30) NOT NULL,
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6),
    latest_lat DOUBLE NULL,
    latest_lon DOUBLE NULL,
    latest_speed DOUBLE,
    latest_heading DOUBLE,
    latest_accuracy DOUBLE,
    last_updated_at DATETIME(6),
    last_sequence_number BIGINT NOT NULL DEFAULT 0,
    tracking_session_id VARCHAR(100),
    route_progress_meters DOUBLE NOT NULL DEFAULT 0,
    current_segment_index INT NOT NULL DEFAULT 0,
    route_deviation_status VARCHAR(30) NOT NULL DEFAULT 'ON_ROUTE',
    interruption_reason VARCHAR(500),
    version BIGINT NOT NULL DEFAULT 0,
    active_driver_id CHAR(36) GENERATED ALWAYS AS (CASE WHEN status = 'ACTIVE' THEN driver_id ELSE NULL END) VIRTUAL,
    active_bus_id CHAR(36) GENERATED ALWAYS AS (CASE WHEN status = 'ACTIVE' THEN bus_id ELSE NULL END) VIRTUAL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_trips_driver FOREIGN KEY (driver_id) REFERENCES users(id),
    CONSTRAINT fk_trips_bus FOREIGN KEY (bus_id) REFERENCES buses(id),
    CONSTRAINT fk_trips_route FOREIGN KEY (route_id) REFERENCES routes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE passenger_tracking_history (
    id CHAR(36) NOT NULL PRIMARY KEY,
    passenger_id CHAR(36) NOT NULL,
    trip_id CHAR(36) NOT NULL,
    bus_id CHAR(36) NOT NULL,
    pickup_lat DOUBLE NOT NULL,
    pickup_lon DOUBLE NOT NULL,
    pickup_name VARCHAR(255) NOT NULL,
    dest_lat DOUBLE NOT NULL,
    dest_lon DOUBLE NOT NULL,
    destination_name VARCHAR(255) NOT NULL,
    tracking_started_at DATETIME(6) NOT NULL,
    tracking_ended_at DATETIME(6),
    status VARCHAR(30) NOT NULL,
    active_passenger_trip_key VARCHAR(80) GENERATED ALWAYS AS (CASE WHEN status = 'TRACKING' THEN CONCAT(passenger_id, ':', trip_id) ELSE NULL END) VIRTUAL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_tracking_passenger FOREIGN KEY (passenger_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_tracking_trip FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE,
    CONSTRAINT fk_tracking_bus FOREIGN KEY (bus_id) REFERENCES buses(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE pickup_requests (
    id CHAR(36) NOT NULL PRIMARY KEY,
    passenger_id CHAR(36) NOT NULL,
    driver_id CHAR(36) NOT NULL,
    trip_id CHAR(36) NOT NULL,
    pickup_lat DOUBLE NOT NULL,
    pickup_lon DOUBLE NOT NULL,
    pickup_name VARCHAR(255),
    note VARCHAR(300),
    status VARCHAR(30) NOT NULL,
    requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    responded_at DATETIME(6),
    expires_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_pickup_passenger FOREIGN KEY (passenger_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_pickup_driver FOREIGN KEY (driver_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_pickup_trip FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE location_history (
    id CHAR(36) NOT NULL PRIMARY KEY,
    trip_id CHAR(36) NOT NULL,
    lat DOUBLE NOT NULL,
    lon DOUBLE NOT NULL,
    accuracy DOUBLE,
    speed DOUBLE,
    heading DOUBLE,
    recorded_at DATETIME(6) NOT NULL,
    sequence_number BIGINT NOT NULL,
    tracking_session_id VARCHAR(100) NOT NULL,
    CONSTRAINT fk_location_history_trip FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE refresh_sessions (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    refresh_token_hash VARCHAR(128) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
