package com.agencecolis.admin.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record AdminUserResponse(
        UUID id,
        String email,
        String displayName,
        String role,
        String linkedLabel,
        String authStatus,
        boolean loginEnabled,
        boolean emailVerified,
        boolean twoFactorEnabled,
        boolean mustResetPassword,
        Instant lastLoginAt,
        LocalDate createdAt,
        boolean superAdmin,
        UUID profileId
) {
}
