package com.agencecolis.provider.web.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminProviderReportResponse(
        UUID id,
        UUID providerProfileId,
        String providerName,
        UUID reporterUserId,
        String reporterLabel,
        String reasonCode,
        String explanationExcerpt,
        Instant createdAt
) {
}