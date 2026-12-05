package com.transport.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GpsLocationUpdateRequest {

    @NotNull(message = "Latitude is required")
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double lat;

    @NotNull(message = "Longitude is required")
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double lon;

    private Double accuracy;
    private Double speed;
    private Double heading;

    @NotNull(message = "Sequence number is required")
    private Long sequenceNumber;

    @NotBlank(message = "Tracking session ID is required")
    private String trackingSessionId;

    private Instant clientTimestamp;
}
