package com.transport.dto.request;

import com.transport.enums.PickupPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RouteSaveRequest {

    private String routeName;

    @NotBlank(message = "Starting location name is required")
    private String startName;

    @NotNull(message = "Starting location is required")
    @Valid
    private CoordinateDto start;

    @NotBlank(message = "Destination location name is required")
    private String destinationName;

    @NotNull(message = "Destination location is required")
    @Valid
    private CoordinateDto destination;

    @NotNull(message = "Pickup policy is required")
    private PickupPolicy pickupPolicy;

    @Valid
    private List<RoutePreviewRequest.StopInputDto> stops = new ArrayList<>();

    @Valid
    private List<RoutePreviewRequest.ApprovedPickupInputDto> approvedPickupPoints = new ArrayList<>();

    private int selectedOptionIndex = 0;

    private boolean confirmed = false;

    // Optional pre-previewed geometry lines ([lon, lat]) when selecting an alternative route from preview
    private List<List<List<Double>>> routeCoordinates;
    private Double distanceMeters;
    private Integer estimatedDurationSeconds;
}
