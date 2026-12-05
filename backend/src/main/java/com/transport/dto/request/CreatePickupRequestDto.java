package com.transport.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class CreatePickupRequestDto {

    @NotNull(message = "Trip ID is required")
    private UUID tripId;

    @NotNull(message = "Pickup latitude is required")
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double lat;

    @NotNull(message = "Pickup longitude is required")
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double lon;

    @Size(max = 255)
    private String pickupName;

    @Size(max = 300)
    private String note;
}
