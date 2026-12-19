package com.agencecolis.provider.web.dto;

import java.util.UUID;

public record VerificationDecisionResponse(
        UUID caseId,
        UUID profileId,
        UUID providerId,
        String status,
        String rejectionReason
) {
}
