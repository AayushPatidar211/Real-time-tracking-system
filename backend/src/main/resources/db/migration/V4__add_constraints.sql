ALTER TABLE users
    ADD CONSTRAINT uq_users_mobile_role UNIQUE (mobile_number, role),
    ADD CONSTRAINT chk_users_role CHECK (role IN ('DRIVER', 'PASSENGER'));

ALTER TABLE buses
    ADD CONSTRAINT uq_buses_registration_number UNIQUE (registration_number);

ALTER TABLE routes
    ADD CONSTRAINT chk_routes_pickup_policy CHECK (pickup_policy IN ('FIXED_STOPS', 'FLEXIBLE_PICKUP', 'BOTH')),
    ADD CONSTRAINT chk_routes_distance_positive CHECK (distance_meters > 0),
    ADD CONSTRAINT chk_routes_duration_positive CHECK (estimated_duration_seconds > 0);

ALTER TABLE trips
    ADD CONSTRAINT chk_trips_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'INTERRUPTED', 'EXPIRED')),
    ADD CONSTRAINT chk_trips_tracking_status CHECK (tracking_status IN ('LIVE', 'DELAYED', 'UNAVAILABLE')),
    ADD CONSTRAINT chk_trips_deviation_status CHECK (route_deviation_status IN ('ON_ROUTE', 'SLIGHT_DEVIATION', 'OFF_ROUTE', 'REVERSING'));

ALTER TABLE passenger_tracking_history
    ADD CONSTRAINT chk_passenger_tracking_status CHECK (status IN ('TRACKING', 'STOPPED', 'BUS_TRIP_ENDED', 'TRACKING_UNAVAILABLE'));

ALTER TABLE pickup_requests
    ADD CONSTRAINT chk_pickup_request_status CHECK (status IN ('PENDING', 'ACKNOWLEDGED', 'DECLINED', 'CANCELLED', 'EXPIRED'));

ALTER TABLE approved_pickup_points
    ADD CONSTRAINT chk_pickup_point_approval CHECK (approval_status IN ('APPROVED', 'REQUIRES_CONFIRMATION', 'RESTRICTED'));

ALTER TABLE approved_pickup_zones
    ADD CONSTRAINT chk_pickup_zone_approval CHECK (approval_status IN ('APPROVED', 'REQUIRES_CONFIRMATION', 'RESTRICTED'));

-- Partial unique indexes preventing duplicate active trips & duplicate active tracking sessions
CREATE UNIQUE INDEX uq_active_trip_driver
    ON trips (driver_id)
    WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX uq_active_trip_bus
    ON trips (bus_id)
    WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX uq_active_passenger_tracking
    ON passenger_tracking_history (passenger_id, trip_id)
    WHERE status = 'TRACKING';

CREATE UNIQUE INDEX uq_location_event
    ON location_history (trip_id, tracking_session_id, sequence_number);
