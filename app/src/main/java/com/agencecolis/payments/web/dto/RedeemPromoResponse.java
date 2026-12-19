package com.agencecolis.payments.web.dto;

import java.math.BigDecimal;

public record RedeemPromoResponse(
        String code,
        String status,
        String kind,
        BigDecimal value,
        boolean subscriptionApplied,
        String planInterval
) {
}
