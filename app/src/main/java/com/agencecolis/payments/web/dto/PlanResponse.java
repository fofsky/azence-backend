package com.agencecolis.payments.web.dto;

public record PlanResponse(
        String code,
        String name,
        long amountCents,
        String currency,
        String interval,
        boolean enabled
) {
}
