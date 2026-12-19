package com.agencecolis.logistics.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record RequestResponse(
        UUID id,
        UUID tripId,
        UUID shipperId,
        String content,
        BigDecimal weightKg,
        String note,
        long pricePerKgCents,
        Long amountCents,
        String status,
        boolean weightConfirmed,
        boolean paid,
        List<String> photoKeys,
        UUID providerId,
        String departureCity,
        String destinationCity,
        LocalDate flightDate,
        String shipperName,
        String trackingCode,
        UUID tripCode,
        String recipientPickupPin,
        String refusalReason,
        UUID contestDisputeId
) {
}
