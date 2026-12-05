package com.transport.dto.response;

import com.transport.enums.PickupPolicy;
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
public class AvailableBusResponse {
    private UUID tripId;
    private UUID busId;
    private String busName;
    private String registrationNumber;
    private UUID routeId;
    private String routeName;
    private String startName;
    private String destinationName;
    private PickupPolicy pickupPolicy;
    private TrackingStatus trackingStatus;
    private RouteDeviationStatus routeDeviationStatus;
    private Instant lastUpdatedAt;
    private Double currentLat;
    private Double currentLon;
    private Double currentSpeed;
    private double busProgressMeters;
    private double pickupProgressMeters;
    private double destinationProgressMeters;

    private String routeMatchStatus;
    private String pickupEligibilityStatus;
    private String eligiblePickupName;
    private double eligiblePickupLat;
    private double eligiblePickupLon;
    private double walkingDistanceMeters;
    private String pickupGuidance;
    private boolean driverAcknowledgementRequired;

    private EtaEstimateDto eta;
}
