package com.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "CHAR(36)", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(name = "lat", nullable = false)
    private Double lat;

    @Column(name = "lon", nullable = false)
    private Double lon;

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
