package com.agencecolis.logistics.web.dto;

public record CityResponse(
        String id,
        String name,
        String country,
        String countryCode,
        String zone,
        boolean active
) {
}
