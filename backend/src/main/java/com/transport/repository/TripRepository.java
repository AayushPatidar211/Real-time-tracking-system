package com.transport.repository;

import com.transport.entity.Trip;
import com.transport.enums.TripStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID> {

    @Query("SELECT t FROM Trip t JOIN FETCH t.bus JOIN FETCH t.route JOIN FETCH t.driver WHERE t.driver.id = :driverId AND t.status = :status")
    Optional<Trip> findActiveByDriverId(@Param("driverId") UUID driverId, @Param("status") TripStatus status);

    boolean existsByDriverIdAndStatus(UUID driverId, TripStatus status);

    boolean existsByBusIdAndStatus(UUID busId, TripStatus status);

    @Query("SELECT t FROM Trip t JOIN FETCH t.bus JOIN FETCH t.route JOIN FETCH t.driver WHERE t.id = :id")
    Optional<Trip> findByIdWithDetails(@Param("id") UUID id);

    Optional<Trip> findByIdAndDriverId(UUID id, UUID driverId);

    @Query(value = "SELECT t FROM Trip t JOIN FETCH t.bus JOIN FETCH t.route WHERE t.driver.id = :driverId ORDER BY t.startedAt DESC",
           countQuery = "SELECT COUNT(t) FROM Trip t WHERE t.driver.id = :driverId")
    Page<Trip> findByDriverIdWithDetails(@Param("driverId") UUID driverId, Pageable pageable);

    @Query("SELECT t FROM Trip t JOIN FETCH t.bus JOIN FETCH t.route WHERE t.status = :status")
    List<Trip> findAllByStatusWithDetails(@Param("status") TripStatus status);

    @Query(value = """
            SELECT t.id
            FROM trips t
            WHERE t.status = 'ACTIVE'
              AND t.tracking_status IN ('LIVE', 'DELAYED')
              AND ST_DWithin(
                  t.confirmed_route_snapshot::geography,
                  ST_SetSRID(ST_MakePoint(:pickupLon, :pickupLat), 4326)::geography,
                  :pickupRadiusMeters
              )
              AND ST_DWithin(
                  t.confirmed_route_snapshot::geography,
                  ST_SetSRID(ST_MakePoint(:destLon, :destLat), 4326)::geography,
                  :destRadiusMeters
              )
            """, nativeQuery = true)
    List<UUID> findCandidateActiveTripIds(
            @Param("pickupLat") double pickupLat,
            @Param("pickupLon") double pickupLon,
            @Param("pickupRadiusMeters") double pickupRadiusMeters,
            @Param("destLat") double destLat,
            @Param("destLon") double destLon,
            @Param("destRadiusMeters") double destRadiusMeters
    );

    @Query(value = """
            SELECT t.id
            FROM trips t
            WHERE t.status = 'ACTIVE'
              AND ST_DWithin(
                  t.confirmed_route_snapshot::geography,
                  ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
                  :radiusMeters
              )
            """, nativeQuery = true)
    List<UUID> findActiveTripIdsNearPoint(
            @Param("lat") double lat,
            @Param("lon") double lon,
            @Param("radiusMeters") double radiusMeters
    );

    @Modifying
    @Query(value = """
            UPDATE trips
            SET latest_location = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326),
                latest_speed = :speed,
                latest_heading = :heading,
                latest_accuracy = :accuracy,
                last_updated_at = :receivedAt,
                last_sequence_number = :sequenceNumber,
                tracking_session_id = :trackingSessionId,
                tracking_status = :trackingStatus,
                route_progress_meters = :routeProgressMeters,
                current_segment_index = :segmentIndex,
                route_deviation_status = :deviationStatus,
                updated_at = :receivedAt,
                version = version + 1
            WHERE id = :tripId
              AND status = 'ACTIVE'
              AND (
                  tracking_session_id IS NULL
                  OR tracking_session_id <> :trackingSessionId
                  OR last_sequence_number < :sequenceNumber
              )
            """, nativeQuery = true)
    int atomicUpdateLocation(
            @Param("tripId") UUID tripId,
            @Param("lat") double lat,
            @Param("lon") double lon,
            @Param("speed") Double speed,
            @Param("heading") Double heading,
            @Param("accuracy") Double accuracy,
            @Param("receivedAt") Instant receivedAt,
            @Param("sequenceNumber") long sequenceNumber,
            @Param("trackingSessionId") String trackingSessionId,
            @Param("trackingStatus") String trackingStatus,
            @Param("routeProgressMeters") double routeProgressMeters,
            @Param("segmentIndex") int segmentIndex,
            @Param("deviationStatus") String deviationStatus
    );
}
