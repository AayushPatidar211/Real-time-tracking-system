package com.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "location_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LocationHistory {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(name = "location", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point location;

    private Double accuracy;
    private Double speed;
    private Double heading;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "sequence_number", nullable = false)
    private Long sequenceNumber;

    @Column(name = "tracking_session_id", nullable = false, length = 100)
    private String trackingSessionId;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
    }
}
