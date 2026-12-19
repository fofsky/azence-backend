package com.agencecolis.provider.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminProviderResponse(
        UUID id,
        String displayName,
        String kind,
        String country,
        String city,
        String destinationCountry,
        List<String> destinationCountries,
        String email,
        String phone,
        Agency agency,
        Representative representative,
        String verificationStatus,
        String rejectionReason,
        String subscriptionStatus,
        List<SubscriptionEntry> subscriptionHistory,
        String connectStatus,
        boolean suspended,
        String suspensionReason,
        long reportCount12m
) {
    public record Agency(String legalName, String address) {
    }

    public record Representative(String fullName, String role, String email, String phone) {
    }

    public record SubscriptionEntry(
            UUID id,
            LocalDate startedOn,
            LocalDate endedOn,
            String status,
            String plan,
            BigDecimal amountUsd,
            boolean refunded,
            String source,
            boolean paidThroughStripe
    ) {
    }
}
