package com.agencecolis.provider.web.dto;

import java.util.UUID;

public record DocumentResponse(UUID id, UUID caseId, String objectKey, String purpose) {
}
