package com.agencecolis.provider.web.dto;

import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.ReviewItem;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PublicReviewsResponse(
        UUID providerId,
        BigDecimal averageRating,
        int reviewCount,
        List<ReviewItem> items
) {
}