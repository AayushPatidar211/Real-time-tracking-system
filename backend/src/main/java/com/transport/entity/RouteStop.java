package com.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "route_stops")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteStop {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "stop_name", nullable = false, length = 255)
    private String stopName;

    @Column(name = "lat", nullable = false)
    private Double lat;

    @Column(name = "lon", nullable = false)
    private Double lon;

    @Column(name = "stop_order", nullable = false)
    private Integer stopOrder;

    @Column(name = "route_progress_meters", nullable = false)
    private Double routeProgressMeters;

    @Column(name = "pickup_allowed", nullable = false)
    @Builder.Default
    private boolean pickupAllowed = true;

    @Column(name = "dropoff_allowed", nullable = false)
    @Builder.Default
    private boolean dropoffAllowed = true;

    @Column(name = "estimated_stop_duration_seconds", nullable = false)
    @Builder.Default
    private Integer estimatedStopDurationSeconds = 60;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
    }
}
