package com.agencecolis.media.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence.r2")
public record R2Properties(
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey
) {
}
