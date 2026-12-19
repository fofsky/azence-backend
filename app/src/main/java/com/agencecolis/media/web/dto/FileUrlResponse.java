package com.agencecolis.media.web.dto;

import java.util.UUID;

public record FileUrlResponse(UUID id, String objectKey, String url) {
}
