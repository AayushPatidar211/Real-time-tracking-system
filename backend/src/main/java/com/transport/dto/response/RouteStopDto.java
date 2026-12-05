package com.transport.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RouteStopDto {
    private UUID id;
    private String stopName;
    private double lat;
    private double lon;
    private int stopOrder;
    private double routeProgressMeters;
    private boolean pickupAllowed;
    private boolean dropoffAllowed;
    private int estimatedStopDurationSeconds;
}
