package com.agencecolis.payments.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PromoWriteRequest(
        @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9]+$") String code,
        @NotBlank @Pattern(regexp = "percent|amount") String kind,
        @NotNull @DecimalMin("0.01") BigDecimal value,
        @NotBlank @Pattern(regexp = "once|count|period") String limit,
        @NotBlank @Pattern(regexp = "month|year") String planInterval,
        Integer maxUses,
        LocalDate expiresAt,
        @Size(max = 255) String email
) {
}
