package com.agencecolis.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "agence.mail.envoy-templates")
public record EnvoyTemplateSlugs(
        String otp,
        String otpEn,
        String travelerWelcome,
        String travelerWelcomeEn,
        String agencyReportWarning,
        String agencyReportWarningEn,
        String disputeNotification,
        String disputeNotificationEn,
        String adminInvite,
        String adminInviteEn,
        String welcome,
        String welcomeEn,
        String parcelArrived,
        String parcelArrivedEn,
        String contactNotification,
        String contactNotificationEn,
        String paymentReceipt,
        String paymentReceiptEn,
        String paymentFailed,
        String paymentFailedEn,
        String invoiceDue,
        String invoiceDueEn,
        String subscriptionRenewal,
        String subscriptionRenewalEn,
        String cardExpiring,
        String cardExpiringEn,
        String subscriptionCanceled,
        String subscriptionCanceledEn,
        String refundIssued,
        String refundIssuedEn,
        String connectActionRequired,
        String connectActionRequiredEn,
        String payoutSent,
        String payoutSentEn,
        String payoutFailed,
        String payoutFailedEn
) {
}