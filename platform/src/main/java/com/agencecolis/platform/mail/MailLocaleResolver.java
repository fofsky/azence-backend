package com.agencecolis.platform.mail;

import java.util.Locale;

public final class MailLocaleResolver {

    private MailLocaleResolver() {
    }

    public static MailLocale resolvePreferredLanguage(String preferredLanguage) {
        if (preferredLanguage == null || preferredLanguage.isBlank()) {
            return MailLocale.FR;
        }
        String normalized = preferredLanguage.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("en")) {
            return MailLocale.EN;
        }
        return MailLocale.FR;
    }

    /**
     * Langue destinataire : le compte n'a pas encore de {@code preferred_language} durable.
     * Les métadonnées Stripe ne sont pas une source fiable ; le français reste le défaut.
     */
    public static MailLocale recipientDefault() {
        return MailLocale.FR;
    }
}
