package com.agencecolis.logistics.web.dto;

import java.util.UUID;

public record ProviderReportResponse(UUID reportId, String status) {
}