package com.transport.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class WalkingRouteRequest {

    @NotNull
    @Valid
    private CoordinateDto origin;

    @NotNull
    @Valid
    private CoordinateDto destination;
}
