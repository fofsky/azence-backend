package com.agencecolis.identity.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TotpLoginRequest(
        @NotBlank String mfaToken,
        @NotBlank @Pattern(regexp = "\\d{6}") String code,
        @Size(max = 64) String deviceId
) {
}
