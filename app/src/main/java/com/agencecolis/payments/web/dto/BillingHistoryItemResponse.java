package com.agencecolis.payments.web.dto;

import java.time.Instant;

public record BillingHistoryItemResponse(
        String id,
        Instant occurredAt,
        String label,
        String plan,
        long amountCents,
        String currency,
        String status
) {
}
