package com.agencecolis.provider.web.dto;

import java.util.List;
import java.util.UUID;

public record AgencyAnalyticsResponse(
        DateRange range,
        Metric impressions,
        RequestMetric requests,
        ParcelMetric parcelsWon,
        ReviewMetric reviews,
        List<ReviewItem> recentReviews
) {
    public record DateRange(String from, String to) {
    }

    public record Metric(long count, Double changePercent) {
    }

    public record RequestMetric(long count, Double changePercent, Double shareOfImpressionsPercent) {
    }

    public record ParcelMetric(long count, Double changePercent, Double conversionFromRequestsPercent) {
    }

    public record ReviewMetric(
            long count,
            Double changePercent,
            Double averageRating,
            Double positiveSharePercent
    ) {
    }

    public record ReviewItem(UUID id, String authorLabel, int rating, String comment, String createdAt) {
    }
}
