package com.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.LineString;

import java.util.UUID;

@Entity
@Table(name = "route_segments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteSegment {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "segment_order", nullable = false)
    private Integer segmentOrder;

    @Column(name = "segment_geometry", nullable = false, columnDefinition = "geometry(LineString, 4326)")
    private LineString segmentGeometry;

    @Column(name = "distance_meters", nullable = false)
    private Double distanceMeters;

    @Column(name = "cumulative_start_distance", nullable = false)
    private Double cumulativeStartDistance;

    @Column(name = "cumulative_end_distance", nullable = false)
    private Double cumulativeEndDistance;

    @Column(name = "estimated_duration_seconds", nullable = false)
    private Double estimatedDurationSeconds;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
    }
}
