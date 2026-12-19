package com.agencecolis.messaging.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ThreadDetailResponse(
        UUID id,
        String subjectType,
        UUID subjectId,
        List<MessageResponse> messages
) {
    public record MessageResponse(
            UUID id,
            UUID authorId,
            String authorRole,
            String text,
            String imageKey,
            Instant sentAt
    ) {
    }
}
