package com.agencecolis.payments.web.dto;

import java.util.List;

public record RevenueResponse(
        String currency,
        long totalAmountCents,
        List<ChargeResponse> recentCharges
) {
}
