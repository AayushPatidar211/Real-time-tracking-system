package com.transport.dto.response;

import com.transport.enums.PickupPolicy;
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
public class RouteResponse {
    private UUID id;
    private UUID driverId;
    private String routeName;
    private String startName;
    private double startLat;
    private double startLon;
    private String destinationName;
    private double destinationLat;
    private double destinationLon;
    private double distanceMeters;
    private int estimatedDurationSeconds;
    private PickupPolicy pickupPolicy;
    private boolean confirmed;
    private int routeVersion;
    private String geometryType;
    private List<List<List<Double>>> coordinates;
    private List<RouteStopDto> stops;
    private List<ApprovedPickupPointDto> approvedPickupPoints;
    private Instant createdAt;
    private Instant updatedAt;
}
