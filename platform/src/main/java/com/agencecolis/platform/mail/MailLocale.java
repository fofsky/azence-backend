package com.agencecolis.platform.mail;

import java.util.Locale;

/**
 * Langue d'envoi des e-mails transactionnels. Aucun champ durable
 * {@code preferred_language} n'existe encore sur l'utilisateur : le français
 * reste la langue par défaut tant que la langue destinataire n'est pas fiable.
 */
public enum MailLocale {
    FR,
    EN;

    public Locale toJavaLocale() {
        return this == EN ? Locale.ENGLISH : Locale.FRENCH;
    }

    public String tag() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MailLocale fromTag(String value) {
        if (value != null && value.trim().toLowerCase(Locale.ROOT).startsWith("en")) {
            return EN;
        }
        return FR;
    }
}
