package com.transport.entity;

import com.transport.config.MySqlSrid4326GeometryJdbcType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "segment_order", nullable = false)
    private Integer segmentOrder;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "segment_geometry", nullable = false, columnDefinition = "LINESTRING SRID 4326")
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
