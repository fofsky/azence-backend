package com.agencecolis.notification.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;

public final class AzenceEmailLocaleResolver {

    private static final Logger log = LoggerFactory.getLogger(AzenceEmailLocaleResolver.class);

    private AzenceEmailLocaleResolver() {
    }

    public static AzenceEmailLocale resolvePreferredLanguage(String preferredLanguage) {
        if (preferredLanguage == null || preferredLanguage.isBlank()) {
            log.debug("No preferred language on account; defaulting email locale to French");
            return AzenceEmailLocale.FR;
        }
        String normalized = preferredLanguage.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("en")) {
            return AzenceEmailLocale.EN;
        }
        return AzenceEmailLocale.FR;
    }

    public static AzenceEmailLocale fromStripeMetadata(Map<String, String> metadata) {
        if (metadata == null) {
            return AzenceEmailLocale.FR;
        }
        return resolvePreferredLanguage(metadata.get("preferred_language"));
    }

    public static AzenceEmailLocale contactInboxLocale() {
        return AzenceEmailLocale.FR;
    }
}