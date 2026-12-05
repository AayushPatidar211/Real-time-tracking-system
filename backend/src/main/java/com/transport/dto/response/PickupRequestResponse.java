package com.transport.dto.response;

import com.transport.enums.PickupRequestStatus;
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
public class PickupRequestResponse {
    private UUID id;
    private UUID tripId;
    private UUID busId;
    private String busName;
    private String registrationNumber;
    private String routeName;
    private UUID passengerId;
    private String passengerName;
    private UUID driverId;
    private double pickupLat;
    private double pickupLon;
    private String pickupName;
    private String note;
    private PickupRequestStatus status;
    private Instant requestedAt;
    private Instant respondedAt;
    private Instant expiresAt;
    private String disclaimer;
}
