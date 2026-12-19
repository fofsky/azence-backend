package com.agencecolis.logistics.service;

import com.agencecolis.platform.error.BadRequestException;

import java.util.Locale;
import java.util.Set;

public final class ProviderReportReason {

    public static final Set<String> CODES = Set.of(
            "misleading_info",
            "unprofessional",
            "fraud_suspected",
            "delivery_issues",
            "other"
    );

    private ProviderReportReason() {
    }

    public static String normalize(String raw) {
        String code = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!CODES.contains(code)) {
            throw new BadRequestException("Invalid report reason.");
        }
        return code;
    }
}