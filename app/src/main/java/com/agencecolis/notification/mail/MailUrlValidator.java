package com.agencecolis.notification.mail;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * Bloque les liens localhost / non HTTPS en profil production (prod / production).
 */
public final class MailUrlValidator {

    private static final Set<String> PRODUCTION_PROFILES = Set.of("prod", "production");

    private MailUrlValidator() {
    }

    public static boolean isProductionProfile(String[] activeProfiles) {
        if (activeProfiles == null) {
            return false;
        }
        for (String profile : activeProfiles) {
            if (profile != null && PRODUCTION_PROFILES.contains(profile.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public static ValidationResult validateCustomerFacingUrl(String url, String configKey, String[] activeProfiles) {
        if (url == null || url.isBlank()) {
            if (isProductionProfile(activeProfiles)) {
                return ValidationResult.blocked(configKey + " is missing in production");
            }
            return ValidationResult.ok();
        }
        String trimmed = url.trim();
        if (!isProductionProfile(activeProfiles)) {
            return ValidationResult.ok();
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("localhost") || lower.contains("127.0.0.1") || lower.startsWith("http://")) {
            return ValidationResult.blocked(configKey + " must be HTTPS and not localhost in production: " + trimmed);
        }
        try {
            URI uri = URI.create(trimmed);
            if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
                return ValidationResult.blocked(configKey + " must use https in production");
            }
        } catch (IllegalArgumentException ex) {
            return ValidationResult.blocked(configKey + " is not a valid URL");
        }
        return ValidationResult.ok();
    }

    public record ValidationResult(boolean allowed, String reason) {
        public static ValidationResult ok() {
            return new ValidationResult(true, null);
        }

        public static ValidationResult blocked(String reason) {
            return new ValidationResult(false, reason);
        }
    }
}