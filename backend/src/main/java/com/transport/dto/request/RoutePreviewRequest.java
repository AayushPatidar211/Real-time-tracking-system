package com.transport.dto.request;

import com.transport.enums.ApprovalStatus;
import com.transport.enums.PickupPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RoutePreviewRequest {

    @NotNull(message = "Origin (starting location) is required")
    @Valid
    private CoordinateDto start;

    @NotNull(message = "Destination location is required")
    @Valid
    private CoordinateDto destination;

    private List<@Valid StopInputDto> stops = new ArrayList<>();

    private PickupPolicy pickupPolicy = PickupPolicy.FIXED_STOPS;

    private boolean alternatives = true;

    @Data
    public static class StopInputDto {
        @NotBlank(message = "Stop name is required")
        private String stopName;
        @NotNull(message = "Stop latitude is required")
        @DecimalMin(value = "-90.0", message = "Stop latitude must be between -90 and 90")
        @DecimalMax(value = "90.0", message = "Stop latitude must be between -90 and 90")
        private Double lat;
        @NotNull(message = "Stop longitude is required")
        @DecimalMin(value = "-180.0", message = "Stop longitude must be between -180 and 180")
        @DecimalMax(value = "180.0", message = "Stop longitude must be between -180 and 180")
        private Double lon;
        private boolean pickupAllowed = true;
        private boolean dropoffAllowed = true;
        private Integer estimatedStopDurationSeconds = 60;

        @AssertTrue(message = "Stop coordinates must be finite numbers")
        public boolean isFiniteCoordinates() {
            return (lat == null || Double.isFinite(lat)) && (lon == null || Double.isFinite(lon));
        }
    }

    @Data
    public static class ApprovedPickupInputDto {
        @NotBlank(message = "Pickup point name is required")
        private String locationName;
        @NotNull(message = "Pickup latitude is required")
        @DecimalMin(value = "-90.0", message = "Pickup latitude must be between -90 and 90")
        @DecimalMax(value = "90.0", message = "Pickup latitude must be between -90 and 90")
        private Double lat;
        @NotNull(message = "Pickup longitude is required")
        @DecimalMin(value = "-180.0", message = "Pickup longitude must be between -180 and 180")
        @DecimalMax(value = "180.0", message = "Pickup longitude must be between -180 and 180")
        private Double lon;
        private boolean pickupAllowed = true;
        private boolean dropoffAllowed = false;
        private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

        @AssertTrue(message = "Pickup point coordinates must be finite numbers")
        public boolean isFiniteCoordinates() {
            return (lat == null || Double.isFinite(lat)) && (lon == null || Double.isFinite(lon));
        }
    }
}
