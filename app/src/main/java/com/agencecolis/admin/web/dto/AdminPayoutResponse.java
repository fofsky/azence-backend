package com.agencecolis.admin.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminPayoutResponse(
        String reference,
        LocalDate on,
        String route,
        BigDecimal weightKg,
        long amountCents,
        String status
) {
}