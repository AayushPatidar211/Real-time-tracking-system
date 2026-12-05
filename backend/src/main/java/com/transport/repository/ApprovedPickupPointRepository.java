package com.transport.repository;

import com.transport.entity.ApprovedPickupPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApprovedPickupPointRepository extends JpaRepository<ApprovedPickupPoint, UUID> {
    List<ApprovedPickupPoint> findByRouteIdOrderByRouteProgressMetersAsc(UUID routeId);
    void deleteByRouteId(UUID routeId);
}
