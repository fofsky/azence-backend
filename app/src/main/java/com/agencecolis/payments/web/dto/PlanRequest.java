package com.agencecolis.payments.web.dto;

import jakarta.validation.constraints.NotBlank;

public record PlanRequest(@NotBlank String plan, String promoCode) {
}
