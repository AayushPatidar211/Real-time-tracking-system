package com.transport.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PassengerSearchRequest {

    @NotNull(message = "Pickup location is required")
    @Valid
    private CoordinateDto pickup;

    @NotNull(message = "Destination location is required")
    @Valid
    private CoordinateDto destination;
}
