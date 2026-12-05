package com.transport.dto.response;

import com.transport.enums.PickupPolicy;
import com.transport.enums.RouteDeviationStatus;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripResponse {
    private UUID id;
    private UUID driverId;
    private String driverName;
    private UUID busId;
    private String busName;
    private String registrationNumber;
    private UUID routeId;
    private String routeName;
    private String startName;
    private String destinationName;
    private double startLat;
    private double startLon;
    private double destinationLat;
    private double destinationLon;
    private double distanceMeters;
    private int estimatedDurationSeconds;
    private PickupPolicy pickupPolicy;
    private int routeVersion;
    private TripStatus status;
    private TrackingStatus trackingStatus;
    private Instant startedAt;
    private Instant endedAt;
    private Double latestLat;
    private Double latestLon;
    private Double latestSpeed;
    private Double latestHeading;
    private Double latestAccuracy;
    private Instant lastUpdatedAt;
    private Double routeProgressMeters;
    private Integer currentSegmentIndex;
    private RouteDeviationStatus routeDeviationStatus;
    private String interruptionReason;
    private String trackingSessionId;
    private Long lastSequenceNumber;
    private List<List<List<Double>>> coordinates;
    private List<RouteStopDto> stops;
    private List<ApprovedPickupPointDto> approvedPickupPoints;
}
