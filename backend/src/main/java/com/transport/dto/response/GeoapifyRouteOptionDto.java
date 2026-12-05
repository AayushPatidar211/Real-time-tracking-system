package com.transport.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeoapifyRouteOptionDto {
    private int index;
    private double distanceMeters;
    private int estimatedDurationSeconds;
    private String geometryType;
    // Always stored as list of line parts, each part is list of [lon, lat]
    private List<List<List<Double>>> coordinates;
    private List<RouteLegDto> legs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RouteLegDto {
        private double distanceMeters;
        private double durationSeconds;
    }
}
