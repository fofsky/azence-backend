package com.agencecolis.platform.mail;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class MailVariableFormatter {

    private MailVariableFormatter() {
    }

    public static String greetingName(String firstName, MailLocale locale) {
        if (firstName != null && !firstName.isBlank()) {
            return firstName.trim();
        }
        return locale == MailLocale.EN ? "there" : "à vous";
    }

    public static String textOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    public static String formatDateOnly(Instant instant, ZoneId zone, MailLocale locale) {
        if (instant == null) {
            return "";
        }
        ZoneId useZone = zone == null ? ZoneId.of("UTC") : zone;
        Locale javaLocale = locale.toJavaLocale();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", javaLocale).withZone(useZone);
        return formatter.format(instant);
    }

    public static String formatInstant(Instant instant, ZoneId zone, MailLocale locale) {
        if (instant == null) {
            return "";
        }
        Locale javaLocale = locale.toJavaLocale();
        String pattern = locale == MailLocale.EN ? "d MMMM yyyy 'at' HH:mm" : "d MMMM yyyy 'à' HH:mm";
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern, javaLocale)
                .withZone(zone == null ? ZoneId.of("UTC") : zone);
        return formatter.format(instant);
    }

    public static String formatAmount(long amountMinor, String currency, MailLocale locale) {
        int fraction = currencyFractionDigits(currency);
        BigDecimal major = BigDecimal.valueOf(amountMinor).movePointLeft(fraction);
        Locale javaLocale = locale.toJavaLocale();
        return major.setScale(fraction, RoundingMode.UNNECESSARY).toPlainString()
                .replace('.', javaLocale == Locale.FRENCH ? ',' : '.');
    }

    public static int currencyFractionDigits(String currency) {
        if (currency == null) {
            return 2;
        }
        return switch (currency.trim().toUpperCase(Locale.ROOT)) {
            case "JPY", "KRW", "VND" -> 0;
            case "BHD", "JOD", "KWD", "OMR", "TND" -> 3;
            default -> 2;
        };
    }
}
