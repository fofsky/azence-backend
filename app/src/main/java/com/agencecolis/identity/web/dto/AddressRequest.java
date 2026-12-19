package com.agencecolis.identity.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank @Size(min = 3, max = 160) String street,
        @NotBlank @Size(min = 2, max = 80) String city,
        @NotBlank @Size(max = 32) String state,
        @NotBlank @Pattern(regexp = "\\d{5}(-\\d{4})?") String zip
) {
}
