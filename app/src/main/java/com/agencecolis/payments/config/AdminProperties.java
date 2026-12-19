package com.agencecolis.payments.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence.admin")
public record AdminProperties(String password) {
}
