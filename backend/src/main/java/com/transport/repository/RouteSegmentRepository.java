package com.transport.repository;

import com.transport.entity.RouteSegment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RouteSegmentRepository extends JpaRepository<RouteSegment, UUID> {
    List<RouteSegment> findByRouteIdOrderBySegmentOrderAsc(UUID routeId);
    void deleteByRouteId(UUID routeId);
}
