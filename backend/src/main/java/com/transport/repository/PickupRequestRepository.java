package com.transport.repository;

import com.transport.entity.PickupRequest;
import com.transport.enums.PickupRequestStatus;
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

public interface PickupRequestRepository extends JpaRepository<PickupRequest, UUID> {

    @Query(value = "SELECT p FROM PickupRequest p JOIN FETCH p.trip t JOIN FETCH t.bus JOIN FETCH t.route JOIN FETCH p.passenger WHERE p.driver.id = :driverId ORDER BY p.requestedAt DESC",
           countQuery = "SELECT COUNT(p) FROM PickupRequest p WHERE p.driver.id = :driverId")
    Page<PickupRequest> findByDriverIdWithDetails(@Param("driverId") UUID driverId, Pageable pageable);

    @Query(value = "SELECT p FROM PickupRequest p JOIN FETCH p.trip t JOIN FETCH t.bus JOIN FETCH t.route WHERE p.passenger.id = :passengerId ORDER BY p.requestedAt DESC",
           countQuery = "SELECT COUNT(p) FROM PickupRequest p WHERE p.passenger.id = :passengerId")
    Page<PickupRequest> findByPassengerIdWithDetails(@Param("passengerId") UUID passengerId, Pageable pageable);

    Optional<PickupRequest> findByTripIdAndPassengerIdAndStatus(UUID tripId, UUID passengerId, PickupRequestStatus status);

    @Query("SELECT p FROM PickupRequest p JOIN FETCH p.passenger JOIN FETCH p.trip t JOIN FETCH t.bus WHERE p.id = :id")
    Optional<PickupRequest> findByIdWithDetails(@Param("id") UUID id);

    @Query("SELECT p FROM PickupRequest p WHERE p.status = 'PENDING' AND p.expiresAt < :now")
    List<PickupRequest> findExpiredPending(@Param("now") Instant now);

    @Query("SELECT p FROM PickupRequest p JOIN FETCH p.passenger JOIN FETCH p.driver JOIN FETCH p.trip t JOIN FETCH t.bus JOIN FETCH t.route WHERE p.trip.id = :tripId AND p.status = :status")
    List<PickupRequest> findByTripIdAndStatusWithDetails(@Param("tripId") UUID tripId, @Param("status") PickupRequestStatus status);

    @Modifying
    @Query("UPDATE PickupRequest p SET p.status = 'EXPIRED' WHERE p.trip.id = :tripId AND p.status = 'PENDING'")
    int expirePendingByTripId(@Param("tripId") UUID tripId);
}
