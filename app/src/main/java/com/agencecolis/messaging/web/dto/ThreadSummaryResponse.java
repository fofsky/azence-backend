package com.agencecolis.messaging.web.dto;

import java.time.Instant;
import java.util.UUID;

public record ThreadSummaryResponse(
        UUID id,
        String subjectType,
        UUID subjectId,
        String lastMessagePreview,
        Instant lastMessageAt
) {
}
