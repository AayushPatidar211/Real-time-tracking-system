package com.transport.repository;

import com.transport.entity.LocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface LocationHistoryRepository extends JpaRepository<LocationHistory, UUID> {

    boolean existsByTripIdAndTrackingSessionIdAndSequenceNumber(
            UUID tripId, String trackingSessionId, Long sequenceNumber);

    List<LocationHistory> findTop10ByTripIdOrderByRecordedAtDesc(UUID tripId);

    @Modifying
    @Query("DELETE FROM LocationHistory l WHERE l.recordedAt < :cutoff")
    int deleteByRecordedAtBefore(@Param("cutoff") Instant cutoff);
}
