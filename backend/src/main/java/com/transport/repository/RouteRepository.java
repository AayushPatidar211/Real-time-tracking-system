package com.transport.repository;

import com.transport.entity.Route;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteRepository extends JpaRepository<Route, UUID> {

    List<Route> findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(UUID driverId);

    Optional<Route> findByIdAndDriverIdAndDeletedFalse(UUID id, UUID driverId);

    @Query("SELECT DISTINCT r FROM Route r LEFT JOIN FETCH r.stops WHERE r.id = :id")
    Optional<Route> findByIdWithStops(@Param("id") UUID id);

    @Query("SELECT DISTINCT r FROM Route r LEFT JOIN FETCH r.segments WHERE r.id = :id")
    Optional<Route> findByIdWithSegments(@Param("id") UUID id);
}
