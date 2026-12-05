package com.transport.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class LocationRouteRequest {

    @NotEmpty(message = "At least 2 waypoints are required")
    @Size(min = 2, max = 25, message = "Between 2 and 25 waypoints are allowed")
    @Valid
    private List<CoordinateDto> waypoints;

    private String mode = "drive";
    private boolean alternatives = false;
}
