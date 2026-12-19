package com.agencecolis.platform.messaging;

import java.util.UUID;

public final class ProviderEvents {

    public static final String EXCHANGE = "agence.events";
    public static final String VERIFICATION_UPDATED = "provider.verification.updated";

    private ProviderEvents() {
    }

    public record VerificationUpdated(
            UUID providerId,
            UUID profileId,
            UUID caseId,
            String status
    ) {
    }
}
