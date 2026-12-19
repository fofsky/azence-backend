package com.agencecolis.logistics.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShipmentResponse(
        UUID id,
        UUID requestId,
        String trackingCode,
        boolean paid,
        String currentStep,
        List<StepEventResponse> steps,
        String recipientPickupPin
) {
    public record StepEventResponse(UUID id, String step, Instant confirmedAt) {
    }
}
