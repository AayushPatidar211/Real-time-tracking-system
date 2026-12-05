package com.transport.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class StartPassengerTrackingRequest {

    @NotNull(message = "Trip ID is required")
    private UUID tripId;

    @NotNull(message = "Pickup location is required")
    @Valid
    private CoordinateDto pickup;

    @NotNull(message = "Destination location is required")
    @Valid
    private CoordinateDto destination;
}
