package com.transport.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BusRequest {

    @NotBlank(message = "Bus name is required")
    @Size(min = 2, max = 120, message = "Bus name must be between 2 and 120 characters")
    private String busName;

    @NotBlank(message = "Bus registration number is required")
    private String registrationNumber;
}
