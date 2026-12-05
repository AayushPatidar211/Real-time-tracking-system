package com.transport.repository;

import com.transport.entity.ApprovedPickupZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApprovedPickupZoneRepository extends JpaRepository<ApprovedPickupZone, UUID> {
    List<ApprovedPickupZone> findByRouteId(UUID routeId);
    void deleteByRouteId(UUID routeId);
}
