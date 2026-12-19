package com.agencecolis.admin.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminDisputeResponse(
        UUID id,
        String kind,
        String subject,
        String summary,
        UUID shipperId,
        UUID providerId,
        String target,
        String targetTo,
        LocalDate openedOn,
        String status,
        List<Note> notes,
        String decision,
        String refundPayer,
        String closeReason,
        UUID shipmentDisputeId,
        LocalDate agencyResolvedOn,
        String agencyClosureMotif,
        Long agencyRefundAmountCents,
        Instant oversightUntil,
        boolean azenceReviewEngaged,
        Long parcelPaidAmountCents,
        String paymentCardBrand,
        String paymentCardLast4
) {
    public record Note(UUID id, String author, String text, LocalDate on) {
    }
}