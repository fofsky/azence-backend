package com.agencecolis.logistics.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TripResponse(
        UUID id,
        UUID providerId,
        String departureCity,
        String destinationCity,
        LocalDate flightDate,
        long pricePerKgCents,
        BigDecimal remainingKg,
        String depositAddress,
        String status,
        boolean providerVerified,
        List<String> parcelTypes,
        UUID tripCode
) {
}
