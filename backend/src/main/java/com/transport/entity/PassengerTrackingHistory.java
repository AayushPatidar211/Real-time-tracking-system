package com.transport.entity;

import com.transport.enums.PassengerTrackingStatus;
import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "passenger_tracking_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PassengerTrackingHistory {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "passenger_id", nullable = false)
    private User passenger;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bus_id", nullable = false)
    private Bus bus;

    @Column(name = "pickup_location", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point pickupLocation;

    @Column(name = "pickup_name", nullable = false, length = 255)
    private String pickupName;

    @Column(name = "destination_location", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point destinationLocation;

    @Column(name = "destination_name", nullable = false, length = 255)
    private String destinationName;

    @Column(name = "tracking_started_at", nullable = false)
    private Instant trackingStartedAt;

    @Column(name = "tracking_ended_at")
    private Instant trackingEndedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PassengerTrackingStatus status;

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
