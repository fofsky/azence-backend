package com.agencecolis.payments.config;

public final class StripeSecrets {

    private StripeSecrets() {
    }

    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim();
        if (key.length() >= 2
                && ((key.startsWith("\"") && key.endsWith("\""))
                || (key.startsWith("'") && key.endsWith("'")))) {
            key = key.substring(1, key.length() - 1).trim();
        }
        if (!key.startsWith("sk_test_")
                && !key.startsWith("sk_live_")
                && !key.startsWith("rk_test_")
                && !key.startsWith("rk_live_")) {
            return null;
        }
        if (key.length() < 40 || key.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        return key;
    }

    public static String normalizePublishable(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim();
        if (key.length() >= 2
                && ((key.startsWith("\"") && key.endsWith("\""))
                || (key.startsWith("'") && key.endsWith("'")))) {
            key = key.substring(1, key.length() - 1).trim();
        }
        if (!key.startsWith("pk_test_") && !key.startsWith("pk_live_")) {
            return null;
        }
        if (key.length() < 20 || key.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        return key;
    }
}
