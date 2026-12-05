package com.transport.entity;

import com.transport.config.MySqlSrid4326GeometryJdbcType;
import com.transport.enums.ApprovalStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

import java.util.UUID;

@Entity
@Table(name = "approved_pickup_points")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovedPickupPoint {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "location", nullable = false, columnDefinition = "POINT SRID 4326")
    private Point location;

    @Column(name = "location_name", nullable = false, length = 255)
    private String locationName;

    @Column(name = "route_progress_meters", nullable = false)
    private Double routeProgressMeters;

    @Column(name = "pickup_allowed", nullable = false)
    @Builder.Default
    private boolean pickupAllowed = true;

    @Column(name = "dropoff_allowed", nullable = false)
    @Builder.Default
    private boolean dropoffAllowed = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 30)
    @Builder.Default
    private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
    }
}
