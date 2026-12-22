package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.EnvoyTemplateSlugs;

final class EnvoyTemplateSlugsFixtures {

    private static final String E = "";

    private EnvoyTemplateSlugsFixtures() {
    }

    static EnvoyTemplateSlugs empty() {
        return new EnvoyTemplateSlugs(
                E, E, E, E, E, E, E, E, E, E,
                E, E, E, E, E, E, E, E, E, E,
                E, E, E, E, E, E, E, E, E, E,
                E, E, E, E, E, E
        );
    }

    static EnvoyTemplateSlugs withOtpFrAndEn() {
        EnvoyTemplateSlugs empty = empty();
        return new EnvoyTemplateSlugs(
                "azence-otp-fr", "azence-otp-en", empty.travelerWelcome(), empty.travelerWelcomeEn(),
                empty.agencyReportWarning(), empty.agencyReportWarningEn(), empty.disputeNotification(), empty.disputeNotificationEn(),
                empty.adminInvite(), empty.adminInviteEn(), empty.welcome(), empty.welcomeEn(),
                empty.parcelArrived(), empty.parcelArrivedEn(), empty.contactNotification(), empty.contactNotificationEn(),
                empty.paymentReceipt(), empty.paymentReceiptEn(), empty.paymentFailed(), empty.paymentFailedEn(),
                empty.invoiceDue(), empty.invoiceDueEn(), empty.subscriptionRenewal(), empty.subscriptionRenewalEn(),
                empty.cardExpiring(), empty.cardExpiringEn(), empty.subscriptionCanceled(), empty.subscriptionCanceledEn(),
                empty.refundIssued(), empty.refundIssuedEn(), empty.connectActionRequired(), empty.connectActionRequiredEn(),
                empty.payoutSent(), empty.payoutSentEn(), empty.payoutFailed(), empty.payoutFailedEn()
        );
    }

    static EnvoyTemplateSlugs withOtpFr() {
        EnvoyTemplateSlugs empty = empty();
        return new EnvoyTemplateSlugs(
                "azence-otp-fr", empty.otpEn(), empty.travelerWelcome(), empty.travelerWelcomeEn(),
                empty.agencyReportWarning(), empty.agencyReportWarningEn(), empty.disputeNotification(), empty.disputeNotificationEn(),
                empty.adminInvite(), empty.adminInviteEn(), empty.welcome(), empty.welcomeEn(),
                empty.parcelArrived(), empty.parcelArrivedEn(), empty.contactNotification(), empty.contactNotificationEn(),
                empty.paymentReceipt(), empty.paymentReceiptEn(), empty.paymentFailed(), empty.paymentFailedEn(),
                empty.invoiceDue(), empty.invoiceDueEn(), empty.subscriptionRenewal(), empty.subscriptionRenewalEn(),
                empty.cardExpiring(), empty.cardExpiringEn(), empty.subscriptionCanceled(), empty.subscriptionCanceledEn(),
                empty.refundIssued(), empty.refundIssuedEn(), empty.connectActionRequired(), empty.connectActionRequiredEn(),
                empty.payoutSent(), empty.payoutSentEn(), empty.payoutFailed(), empty.payoutFailedEn()
        );
    }
}