CREATE TABLE users (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    mobile_verified BOOLEAN NOT NULL DEFAULT FALSE,
    verification_status VARCHAR(40) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE buses (
    id UUID PRIMARY KEY,
    driver_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    bus_name VARCHAR(120) NOT NULL,
    registration_number VARCHAR(30) NOT NULL,
    ownership_verification_status VARCHAR(40) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE routes (
    id UUID PRIMARY KEY,
    driver_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    route_name VARCHAR(160),
    start_name VARCHAR(255) NOT NULL,
    start_location geometry(Point, 4326) NOT NULL,
    destination_name VARCHAR(255) NOT NULL,
    destination_location geometry(Point, 4326) NOT NULL,
    route_geometry geometry(Geometry, 4326) NOT NULL,
    distance_meters DOUBLE PRECISION NOT NULL,
    estimated_duration_seconds INTEGER NOT NULL,
    pickup_policy VARCHAR(30) NOT NULL,
    confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    route_version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE route_stops (
    id UUID PRIMARY KEY,
    route_id UUID NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    stop_name VARCHAR(255) NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    stop_order INTEGER NOT NULL,
    route_progress_meters DOUBLE PRECISION NOT NULL,
    pickup_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    dropoff_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    estimated_stop_duration_seconds INTEGER NOT NULL DEFAULT 60
);

CREATE TABLE route_segments (
    id UUID PRIMARY KEY,
    route_id UUID NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    segment_order INTEGER NOT NULL,
    segment_geometry geometry(LineString, 4326) NOT NULL,
    distance_meters DOUBLE PRECISION NOT NULL,
    cumulative_start_distance DOUBLE PRECISION NOT NULL,
    cumulative_end_distance DOUBLE PRECISION NOT NULL,
    estimated_duration_seconds DOUBLE PRECISION NOT NULL
);

CREATE TABLE approved_pickup_points (
    id UUID PRIMARY KEY,
    route_id UUID NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    location geometry(Point, 4326) NOT NULL,
    location_name VARCHAR(255) NOT NULL,
    route_progress_meters DOUBLE PRECISION NOT NULL,
    pickup_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    dropoff_allowed BOOLEAN NOT NULL DEFAULT FALSE,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED'
);

CREATE TABLE approved_pickup_zones (
    id UUID PRIMARY KEY,
    route_id UUID NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    zone_geometry geometry(Polygon, 4326) NOT NULL,
    zone_name VARCHAR(255) NOT NULL,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED'
);

CREATE TABLE trips (
    id UUID PRIMARY KEY,
    driver_id UUID NOT NULL REFERENCES users(id),
    bus_id UUID NOT NULL REFERENCES buses(id),
    route_id UUID NOT NULL REFERENCES routes(id),
    confirmed_route_snapshot geometry(Geometry, 4326) NOT NULL,
    route_version INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    tracking_status VARCHAR(30) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    latest_location geometry(Point, 4326),
    latest_speed DOUBLE PRECISION,
    latest_heading DOUBLE PRECISION,
    latest_accuracy DOUBLE PRECISION,
    last_updated_at TIMESTAMPTZ,
    last_sequence_number BIGINT NOT NULL DEFAULT 0,
    tracking_session_id VARCHAR(100),
    route_progress_meters DOUBLE PRECISION NOT NULL DEFAULT 0,
    current_segment_index INTEGER NOT NULL DEFAULT 0,
    route_deviation_status VARCHAR(30) NOT NULL DEFAULT 'ON_ROUTE',
    interruption_reason VARCHAR(500),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE passenger_tracking_history (
    id UUID PRIMARY KEY,
    passenger_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    bus_id UUID NOT NULL REFERENCES buses(id),
    pickup_location geometry(Point, 4326) NOT NULL,
    pickup_name VARCHAR(255) NOT NULL,
    destination_location geometry(Point, 4326) NOT NULL,
    destination_name VARCHAR(255) NOT NULL,
    tracking_started_at TIMESTAMPTZ NOT NULL,
    tracking_ended_at TIMESTAMPTZ,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE pickup_requests (
    id UUID PRIMARY KEY,
    passenger_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    driver_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    pickup_location geometry(Point, 4326) NOT NULL,
    pickup_name VARCHAR(255),
    note VARCHAR(300),
    status VARCHAR(30) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE location_history (
    id UUID PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    location geometry(Point, 4326) NOT NULL,
    accuracy DOUBLE PRECISION,
    speed DOUBLE PRECISION,
    heading DOUBLE PRECISION,
    recorded_at TIMESTAMPTZ NOT NULL,
    sequence_number BIGINT NOT NULL,
    tracking_session_id VARCHAR(100) NOT NULL
);

CREATE TABLE refresh_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    refresh_token_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
