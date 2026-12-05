package com.transport.dto.response;

import com.transport.enums.ApprovalStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApprovedPickupPointDto {
    private UUID id;
    private String locationName;
    private double lat;
    private double lon;
    private double routeProgressMeters;
    private boolean pickupAllowed;
    private boolean dropoffAllowed;
    private ApprovalStatus approvalStatus;
}
