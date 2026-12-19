package com.agencecolis.identity.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterShipperRequest(
        @NotBlank @Size(min = 2, max = 80) String firstName,
        @NotBlank @Size(min = 2, max = 80) String lastName,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 2, max = 2) String phoneCountryIso,
        @NotBlank @Size(max = 32) String phone,
        @NotBlank @Size(min = 8, max = 72) String password
) {
}
