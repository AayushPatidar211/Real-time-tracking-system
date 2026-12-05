package com.transport.dto.request;

import com.transport.enums.ApprovalStatus;
import com.transport.enums.PickupPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RoutePreviewRequest {

    @NotNull(message = "Starting location is required")
    @Valid
    private CoordinateDto start;

    @NotNull(message = "Destination location is required")
    @Valid
    private CoordinateDto destination;

    @Valid
    private List<StopInputDto> stops = new ArrayList<>();

    private PickupPolicy pickupPolicy = PickupPolicy.FIXED_STOPS;

    private boolean alternatives = true;

    @Data
    public static class StopInputDto {
        @NotBlank(message = "Stop name is required")
        private String stopName;
        @NotNull
        private Double lat;
        @NotNull
        private Double lon;
        private boolean pickupAllowed = true;
        private boolean dropoffAllowed = true;
        private Integer estimatedStopDurationSeconds = 60;
    }

    @Data
    public static class ApprovedPickupInputDto {
        @NotBlank(message = "Pickup point name is required")
        private String locationName;
        @NotNull
        private Double lat;
        @NotNull
        private Double lon;
        private boolean pickupAllowed = true;
        private boolean dropoffAllowed = false;
        private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;
    }
}
