package com.transport.dto.response;

import com.transport.enums.VerificationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BusResponse {
    private UUID id;
    private UUID driverId;
    private String driverName;
    private String busName;
    private String registrationNumber;
    private VerificationStatus ownershipVerificationStatus;
    private boolean inActiveTrip;
    private Instant createdAt;
    private Instant updatedAt;
}
