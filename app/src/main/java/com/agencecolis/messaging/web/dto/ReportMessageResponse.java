package com.agencecolis.messaging.web.dto;

import java.util.UUID;

public record ReportMessageResponse(UUID disputeId, String status) {
}