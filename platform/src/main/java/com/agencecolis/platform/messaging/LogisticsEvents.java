package com.agencecolis.platform.messaging;

import java.util.UUID;

public final class LogisticsEvents {

    public static final String EXCHANGE = "agence.events";
    public static final String REQUEST_ACCEPTED = "logistics.request.accepted";
    public static final String SHIPMENT_STEP_UPDATED = "logistics.shipment.step.updated";

    private LogisticsEvents() {
    }

    public record RequestAccepted(
            UUID requestId,
            UUID tripId,
            UUID shipmentId,
            UUID providerId,
            UUID shipperId,
            long amountCents
    ) {
    }

    public record ShipmentStepUpdated(
            UUID shipmentId,
            UUID requestId,
            String trackingCode,
            String step,
            UUID stepEventId
    ) {
    }
}
