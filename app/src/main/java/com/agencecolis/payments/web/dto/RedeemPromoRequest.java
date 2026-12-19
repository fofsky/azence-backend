package com.agencecolis.payments.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedeemPromoRequest(@NotBlank @Size(max = 32) String code) {
}
