package com.transport.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeocodingPlaceDto {
    private String placeId;
    private String name;
    private String formattedAddress;
    private String city;
    private String state;
    private String country;
    private Double lat;
    private Double lon;
    private String category;
}
