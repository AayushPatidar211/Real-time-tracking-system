package com.transport.entity;

import com.transport.enums.ApprovalStatus;
import jakarta.persistence.*;
import lombok.*;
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
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "zone_geometry", nullable = false, columnDefinition = "geometry(Polygon, 4326)")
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
