package com.agencecolis.notification.mail;

import java.util.Locale;

public enum AzenceEmailLocale {
    FR,
    EN;

    public Locale toJavaLocale() {
        return this == EN ? Locale.ENGLISH : Locale.FRENCH;
    }

    public String tag() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static AzenceEmailLocale fromTag(String value) {
        if (value != null && value.trim().equalsIgnoreCase("en")) {
            return EN;
        }
        return FR;
    }
}