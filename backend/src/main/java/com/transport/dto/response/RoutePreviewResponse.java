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
public class RoutePreviewResponse {
    private String startName;
    private String destinationName;
    private List<GeoapifyRouteOptionDto> routeOptions;
    private List<RouteStopDto> previewStops;
}
