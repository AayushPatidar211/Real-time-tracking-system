package com.transport.dto.response;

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
public class TripRouteEvent {
    private UUID tripId;
    private int routeVersion;
    private String startName;
    private String destinationName;
    private double distanceMeters;
    private int estimatedDurationSeconds;
    private List<List<List<Double>>> coordinates;
    private List<RouteStopDto> stops;
    private Instant timestamp;
}
