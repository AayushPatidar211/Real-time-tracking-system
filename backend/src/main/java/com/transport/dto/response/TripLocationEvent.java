package com.transport.dto.response;

import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripLocationEvent {
    private UUID tripId;
    private double lat;
    private double lon;
    private Double speed;
    private Double heading;
    private Double accuracy;
    private TrackingStatus trackingStatus;
    private double routeProgressMeters;
    private int currentSegmentIndex;
    private RouteDeviationStatus routeDeviationStatus;
    private Instant lastUpdatedAt;
    private long sequenceNumber;
    private String trackingSessionId;
    private boolean accepted;
    private String rejectionReason;
}
