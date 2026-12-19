package com.agencecolis.payments.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ChargeRequest(
        @NotNull UUID requestId,
        @NotNull UUID providerId,
        @Positive long amountCents,
        @NotBlank @Size(min = 3, max = 3) String currency
) {
}
