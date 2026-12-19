package com.agencecolis.provider.web.dto;

import java.time.Instant;
import java.util.List;

public record ProviderReportSummaryResponse(
        long distinctCount12m,
        long totalLifetime,
        Instant lastReportAt,
        List<AdminProviderReportResponse> recent
) {
}