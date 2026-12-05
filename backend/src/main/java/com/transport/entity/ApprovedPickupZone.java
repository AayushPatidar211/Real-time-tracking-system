package com.transport.entity;

import com.transport.config.MySqlSrid4326GeometryJdbcType;
import com.transport.enums.ApprovalStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Polygon;

import java.util.UUID;

@Entity
@Table(name = "approved_pickup_zones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovedPickupZone {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @JdbcType(MySqlSrid4326GeometryJdbcType.class)
    @Column(name = "zone_geometry", nullable = false, columnDefinition = "POLYGON SRID 4326")
    private Polygon zoneGeometry;

    @Column(name = "zone_name", nullable = false, length = 255)
    private String zoneName;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 30)
    @Builder.Default
    private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
    }
}
