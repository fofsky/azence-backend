package com.agencecolis.admin.web.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminTravelerResponse(
        UUID id,
        String fullName,
        String login,
        String email,
        String phone,
        String idDocumentNumber,
        String defaultDestinationCountry,
        String activeTripBarcode,
        String status,
        boolean mobileAccessEnabled,
        boolean canConfirmHandover,
        String badgePhotoUrl,
        Instant createdAt,
        UUID agencyId,
        String agencyName
) {
}
