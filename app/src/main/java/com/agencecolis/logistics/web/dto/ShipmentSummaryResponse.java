package com.agencecolis.logistics.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ShipmentSummaryResponse(
        UUID id,
        UUID requestId,
        UUID tripId,
        String departureCity,
        String destinationCity,
        String trackingCode,
        boolean paid,
        String currentStep,
        String content,
        BigDecimal weightKg,
        Long amountCents,
        LocalDate flightDate,
        UUID providerId,
        String depositAddress,
        String recipientPickupPin
) {
}
