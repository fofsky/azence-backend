package com.agencecolis.notification.mail;

import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.MailVariableFormatter;

import java.time.Instant;
import java.time.ZoneId;

public final class EmailVariableFormatter {

    private EmailVariableFormatter() {
    }

    public static String greetingName(String firstName, AzenceEmailLocale locale) {
        return MailVariableFormatter.greetingName(firstName, toMail(locale));
    }

    public static String textOrEmpty(String value) {
        return MailVariableFormatter.textOrEmpty(value);
    }

    public static String formatDateOnly(Instant instant, ZoneId zone, AzenceEmailLocale locale) {
        return MailVariableFormatter.formatDateOnly(instant, zone, toMail(locale));
    }

    public static String formatInstant(Instant instant, ZoneId zone, AzenceEmailLocale locale) {
        return MailVariableFormatter.formatInstant(instant, zone, toMail(locale));
    }

    public static String formatAmount(long amountMinor, String currency, AzenceEmailLocale locale) {
        return MailVariableFormatter.formatAmount(amountMinor, currency, toMail(locale));
    }

    public static int currencyFractionDigits(String currency) {
        return MailVariableFormatter.currencyFractionDigits(currency);
    }

    public static long toMinor(long amount, String currency) {
        return amount;
    }

    private static MailLocale toMail(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN ? MailLocale.EN : MailLocale.FR;
    }
}
