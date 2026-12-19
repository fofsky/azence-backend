package com.agencecolis.messaging.web.dto;

import java.time.Instant;
import java.util.UUID;

public record MessageCreatedResponse(
        UUID id,
        UUID threadId,
        UUID authorId,
        String authorRole,
        String text,
        String imageKey,
        Instant sentAt
) {
}
