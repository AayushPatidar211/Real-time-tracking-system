package com.transport.dto.response;

import com.transport.enums.PassengerTrackingStatus;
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
public class PassengerTrackingResponse {
    private UUID trackingId;
    private UUID tripId;
    private UUID busId;
    private String busName;
    private String registrationNumber;
    private UUID routeId;
    private String routeName;
    private String startName;
    private String destinationName;
    private PickupPolicy pickupPolicy;
    private int routeVersion;

    private PassengerTrackingStatus trackingLifecycleStatus;
    private TripStatus tripStatus;
    private TrackingStatus gpsTrackingStatus;
    private RouteDeviationStatus routeDeviationStatus;
    private String interruptionReason;

    private String pickupName;
    private double pickupLat;
    private double pickupLon;
    private String passengerDestinationName;
    private double passengerDestinationLat;
    private double passengerDestinationLon;

    private Double busLat;
    private Double busLon;
    private Double busSpeed;
    private Double busHeading;
    private Double busAccuracy;
    private Instant lastUpdatedAt;
    private double busProgressMeters;
    private double pickupProgressMeters;
    private double destinationProgressMeters;

    private Instant trackingStartedAt;
    private Instant trackingEndedAt;

    private EtaEstimateDto eta;
    private String pickupGuidance;
    private boolean eligibleToTrack;

    private List<List<List<Double>>> routeCoordinates;
    private List<RouteStopDto> stops;
    private List<ApprovedPickupPointDto> approvedPickupPoints;
}
