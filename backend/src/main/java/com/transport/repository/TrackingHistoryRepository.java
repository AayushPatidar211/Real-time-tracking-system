package com.transport.repository;

import com.transport.entity.PassengerTrackingHistory;
import com.transport.enums.PassengerTrackingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrackingHistoryRepository extends JpaRepository<PassengerTrackingHistory, UUID> {

    @Query(value = "SELECT p FROM PassengerTrackingHistory p JOIN FETCH p.bus JOIN FETCH p.trip t JOIN FETCH t.route WHERE p.passenger.id = :passengerId ORDER BY p.trackingStartedAt DESC",
           countQuery = "SELECT COUNT(p) FROM PassengerTrackingHistory p WHERE p.passenger.id = :passengerId")
    Page<PassengerTrackingHistory> findByPassengerIdWithDetails(@Param("passengerId") UUID passengerId, Pageable pageable);

    @Query("SELECT p FROM PassengerTrackingHistory p JOIN FETCH p.bus JOIN FETCH p.trip t JOIN FETCH t.route WHERE p.passenger.id = :passengerId AND p.status = 'TRACKING'")
    List<PassengerTrackingHistory> findActiveByPassengerId(@Param("passengerId") UUID passengerId);

    Optional<PassengerTrackingHistory> findByPassengerIdAndTripIdAndStatus(
            UUID passengerId, UUID tripId, PassengerTrackingStatus status);

    Optional<PassengerTrackingHistory> findByIdAndPassengerId(UUID id, UUID passengerId);

    List<PassengerTrackingHistory> findByTripIdAndStatus(UUID tripId, PassengerTrackingStatus status);

    boolean existsByBusId(UUID busId);
}
