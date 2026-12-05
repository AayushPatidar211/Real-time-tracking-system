package com.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.Point;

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
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "stop_name", nullable = false, length = 255)
    private String stopName;

    @Column(name = "location", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point location;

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
