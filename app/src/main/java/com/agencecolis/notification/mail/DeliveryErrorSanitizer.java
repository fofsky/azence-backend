package com.agencecolis.notification.mail;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Nettoie les messages d'erreur stockés en base (pas de secret, OTP, corps HTTP complet).
 */
public final class DeliveryErrorSanitizer {

    private static final int MAX_LEN = 500;
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(password|passwd|secret|token|api[_-]?key|authorization|bearer\\s+|otp|code\\s*:\\s*\\d{4,})"
    );

    private DeliveryErrorSanitizer() {
    }

    public static String sanitize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.replace('\r', ' ').replace('\n', ' ').trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.length() > 2000) {
            trimmed = trimmed.substring(0, 2000);
        }
        if (SENSITIVE.matcher(trimmed).find()) {
            return "Envoy delivery failed (details redacted)";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("envoy rejected") || lower.startsWith("idempotency") || lower.contains("recipient removed")) {
            return truncate(trimmed);
        }
        int colon = trimmed.indexOf(':');
        if (colon > 0 && colon < 80) {
            return truncate(trimmed.substring(0, colon).trim());
        }
        return truncate(trimmed.length() > 120 ? trimmed.substring(0, 120).trim() : trimmed);
    }

    private static String truncate(String value) {
        if (value.length() <= MAX_LEN) {
            return value;
        }
        return value.substring(0, MAX_LEN - 3) + "...";
    }
}