package com.transport.entity;

import com.transport.config.MySqlSrid4326GeometryJdbcType;
import com.transport.enums.PickupPolicy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "routes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Route {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @Column(name = "route_name", length = 160)
    private String routeName;

    @Column(name = "start_name", nullable = false, length = 255)
    private String startName;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "start_location", nullable = false, columnDefinition = "POINT SRID 4326")
    private Point startLocation;

    @Column(name = "destination_name", nullable = false, length = 255)
    private String destinationName;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "destination_location", nullable = false, columnDefinition = "POINT SRID 4326")
    private Point destinationLocation;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "route_geometry", nullable = false, columnDefinition = "GEOMETRY SRID 4326")
    private Geometry routeGeometry;

    @Column(name = "distance_meters", nullable = false)
    private Double distanceMeters;

    @Column(name = "estimated_duration_seconds", nullable = false)
    private Integer estimatedDurationSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "pickup_policy", nullable = false, length = 30)
    private PickupPolicy pickupPolicy;

    @Column(name = "confirmed", nullable = false)
    @Builder.Default
    private boolean confirmed = false;

    @Column(name = "route_version", nullable = false)
    @Builder.Default
    private Integer routeVersion = 1;

    @OneToMany(mappedBy = "route", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stopOrder ASC")
    @Builder.Default
    private List<RouteStop> stops = new ArrayList<>();

    @OneToMany(mappedBy = "route", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("segmentOrder ASC")
    @Builder.Default
    private List<RouteSegment> segments = new ArrayList<>();

    @OneToMany(mappedBy = "route", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("routeProgressMeters ASC")
    @Builder.Default
    private List<ApprovedPickupPoint> approvedPickupPoints = new ArrayList<>();

    @OneToMany(mappedBy = "route", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ApprovedPickupZone> approvedPickupZones = new ArrayList<>();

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
