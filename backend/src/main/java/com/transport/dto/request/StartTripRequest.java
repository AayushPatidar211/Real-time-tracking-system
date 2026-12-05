package com.transport.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
public class StartTripRequest {

    @NotNull(message = "Bus selection is required")
    private UUID busId;

    @NotNull(message = "Route selection is required")
    private UUID routeId;

    @NotNull(message = "Current GPS latitude is required to start a trip")
    @DecimalMin(value = "-90.0")
    @DecimalMax(value = "90.0")
    private Double lat;

    @NotNull(message = "Current GPS longitude is required to start a trip")
    @DecimalMin(value = "-180.0")
    @DecimalMax(value = "180.0")
    private Double lon;

    @NotNull(message = "GPS accuracy is required")
    private Double accuracy;

    private Double speed;
    private Double heading;
    private String trackingSessionId;
    private Instant clientTimestamp;
}
