package com.agencecolis.payments.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdatePlansRequest(@NotEmpty List<@Valid PlanChange> plans) {
    public record PlanChange(
            @NotBlank @Size(max = 16) String code,
            @Positive long amountCents,
            boolean enabled
    ) {
    }

    @Override
    public String toString() {
        return "UpdatePlansRequest[plans=" + plans + "]";
    }
}
