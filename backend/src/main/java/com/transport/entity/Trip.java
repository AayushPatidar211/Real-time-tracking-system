package com.transport.entity;

import com.transport.config.MySqlSrid4326GeometryJdbcType;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trips")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Trip {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bus_id", nullable = false)
    private Bus bus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "confirmed_route_snapshot", nullable = false, columnDefinition = "GEOMETRY SRID 4326")
    private Geometry confirmedRouteSnapshot;

    @Column(name = "route_version", nullable = false)
    private Integer routeVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TripStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "tracking_status", nullable = false, length = 30)
    private TrackingStatus trackingStatus;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "latest_location", columnDefinition = "POINT SRID 4326")
    private Point latestLocation;

    @Column(name = "latest_speed")
    private Double latestSpeed;

    @Column(name = "latest_heading")
    private Double latestHeading;

    @Column(name = "latest_accuracy")
    private Double latestAccuracy;

    @Column(name = "last_updated_at")
    private Instant lastUpdatedAt;

    @Column(name = "last_sequence_number", nullable = false)
    @Builder.Default
    private Long lastSequenceNumber = 0L;

    @Column(name = "tracking_session_id", length = 100)
    private String trackingSessionId;

    @Column(name = "route_progress_meters", nullable = false)
    @Builder.Default
    private Double routeProgressMeters = 0.0;

    @Column(name = "current_segment_index", nullable = false)
    @Builder.Default
    private Integer currentSegmentIndex = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "route_deviation_status", nullable = false, length = 30)
    @Builder.Default
    private RouteDeviationStatus routeDeviationStatus = RouteDeviationStatus.ON_ROUTE;

    @Column(name = "interruption_reason", length = 500)
    private String interruptionReason;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
