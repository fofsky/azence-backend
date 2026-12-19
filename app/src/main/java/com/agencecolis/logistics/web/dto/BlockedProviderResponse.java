package com.agencecolis.logistics.web.dto;

import java.time.Instant;
import java.util.UUID;

public record BlockedProviderResponse(
        UUID providerUserId,
        UUID providerProfileId,
        String displayName,
        Instant blockedAt
) {
}