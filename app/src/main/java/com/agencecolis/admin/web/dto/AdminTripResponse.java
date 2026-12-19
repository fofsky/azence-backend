package com.agencecolis.admin.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminTripResponse(
        UUID id,
        UUID providerId,
        UUID providerProfileId,
        String agency,
        String originCity,
        String destinationCity,
        LocalDate departsOn,
        long pricePerKgCents,
        BigDecimal remainingKg,
        String depositPoint,
        List<String> parcelTypes,
        String status
) {
}