package com.agencecolis.payments.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PromoResponse(
        UUID id,
        String code,
        String kind,
        BigDecimal value,
        boolean active,
        String limit,
        String planInterval,
        Integer maxUses,
        LocalDate expiresAt,
        int usedCount,
        String email
) {
}
