package com.agencecolis.admin.web.dto;

import java.time.LocalDate;
import java.util.UUID;

public record AdminAuditResponse(
        UUID id,
        String operator,
        String action,
        String target,
        String targetTo,
        LocalDate on
) {
}