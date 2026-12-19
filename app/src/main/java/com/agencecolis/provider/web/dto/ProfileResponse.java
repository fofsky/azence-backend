package com.agencecolis.provider.web.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ProfileResponse(
        UUID id,
        UUID userId,
        String kind,
        String displayName,
        String bio,
        String coverKey,
        String verificationStatus,
        BigDecimal rating,
        Integer reviewCount,
        int completedDeliveries,
        String phone,
        boolean phonePublic,
        List<String> dropOffPoints,
        List<String> destinationCountries
) {
}
