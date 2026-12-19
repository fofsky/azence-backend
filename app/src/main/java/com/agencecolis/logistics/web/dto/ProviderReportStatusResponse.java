package com.agencecolis.logistics.web.dto;

import java.time.Instant;

public record ProviderReportStatusResponse(boolean canReport, Instant nextReportAllowedAt) {
}