package com.agencecolis.media.web.dto;

import java.util.UUID;

public record SignUploadResponse(
        UUID id,
        String objectKey,
        String uploadUrl,
        String contentType,
        long sizeBytes
) {
}
