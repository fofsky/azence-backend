package com.agencecolis.identity.web.dto;

import com.agencecolis.platform.identity.ProviderKind;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterProviderRequest(
        @NotNull ProviderKind kind,
        @NotBlank @Size(min = 2, max = 80) String firstName,
        @NotBlank @Size(min = 2, max = 80) String lastName,
        @NotBlank @Size(min = 2, max = 160) String commercialName,
        @NotBlank @Size(max = 20) String phone,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password
) {
}
