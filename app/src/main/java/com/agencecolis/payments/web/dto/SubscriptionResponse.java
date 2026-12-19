package com.agencecolis.payments.web.dto;

import java.time.Instant;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        String plan,
        String status,
        Instant renewalAt
) {
}
