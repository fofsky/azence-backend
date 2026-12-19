package com.agencecolis.identity.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PushTokenRequest(
        @NotBlank @Size(max = 200) String token,
        @NotBlank @Pattern(regexp = "ios|android") String platform
) {
}
