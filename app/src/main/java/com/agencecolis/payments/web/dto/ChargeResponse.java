package com.agencecolis.payments.web.dto;

import java.util.UUID;

public record ChargeResponse(
        UUID id,
        UUID requestId,
        long amountCents,
        String currency,
        String status,
        String clientSecret,
        String recipientPickupPin
) {
}
