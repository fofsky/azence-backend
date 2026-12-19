package com.agencecolis.logistics.web.dto;

import java.util.UUID;

public record ContestRefusalResponse(UUID disputeId, String status) {
}