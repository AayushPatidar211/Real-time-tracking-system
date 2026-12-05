package com.transport.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EtaEstimateDto {
    private boolean etaAvailable;
    private boolean uncertain;
    private boolean stationary;
    private Integer etaMinMinutes;
    private Integer etaMaxMinutes;
    private Integer etaSeconds;
    private Integer destinationEtaMinutes;
    private double remainingRoadDistanceMeters;
    private double remainingToDestinationMeters;
    private String displayText;
    private String reason;
}
