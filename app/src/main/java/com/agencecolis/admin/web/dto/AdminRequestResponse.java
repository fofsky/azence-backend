package com.agencecolis.admin.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminRequestResponse(
        UUID id,
        UUID tripId,
        UUID shipperId,
        String route,
        String shipperName,
        BigDecimal weightKg,
        String message,
        String status,
        Long amountCents,
        long pricePerKgCents,
        Instant sentAt
) {
}