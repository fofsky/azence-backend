package com.agencecolis.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence.mail")
public record NotifyProperties(
        String from,
        String contactInbox,
        boolean emailEnabled,
        boolean stripeEmailsEnabled,
        boolean legacyFallbackOnConfigError,
        String appPublicUrl,
        String agencyDashboardUrl,
        Envoy envoy
) {
    public record Envoy(String baseUrl, String apiKey, String webhookSecret) {
        public boolean configured() {
            return apiKey != null && !apiKey.isBlank() && baseUrl != null && !baseUrl.isBlank();
        }
    }
}
