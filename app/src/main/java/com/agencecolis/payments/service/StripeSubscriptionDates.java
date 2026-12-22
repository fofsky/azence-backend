package com.agencecolis.payments.service;

import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.MailVariableFormatter;
import com.stripe.model.Subscription;

import java.time.Instant;
import java.time.ZoneId;

public final class StripeSubscriptionDates {

    private StripeSubscriptionDates() {
    }

    public static Instant endInstant(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        if (subscription.getEndedAt() != null) {
            return Instant.ofEpochSecond(subscription.getEndedAt());
        }
        if (subscription.getCanceledAt() != null) {
            return Instant.ofEpochSecond(subscription.getCanceledAt());
        }
        if (subscription.getCancelAt() != null) {
            return Instant.ofEpochSecond(subscription.getCancelAt());
        }
        Long periodEnd = StripeBillingModelAccess.currentPeriodEnd(subscription);
        if (periodEnd != null) {
            return Instant.ofEpochSecond(periodEnd);
        }
        return null;
    }

    public static String formattedEnd(Subscription subscription, MailLocale locale) {
        Instant end = endInstant(subscription);
        if (end == null) {
            return "";
        }
        return MailVariableFormatter.formatDateOnly(end, ZoneId.of("UTC"), locale);
    }
}
