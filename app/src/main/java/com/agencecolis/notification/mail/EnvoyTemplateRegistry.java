package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.EnvoyTemplateSlugs;
import com.agencecolis.platform.mail.MailLocale;
import org.springframework.stereotype.Component;

@Component
public class EnvoyTemplateRegistry {

    private final EnvoyTemplateSlugs slugs;

    public EnvoyTemplateRegistry(EnvoyTemplateSlugs slugs) {
        this.slugs = slugs;
    }

    public String slug(AzenceEmailEvent event, AzenceEmailLocale locale) {
        return slug(event, toMailLocale(locale));
    }

    public String slug(AzenceEmailEvent event, MailLocale locale) {
        return switch (event) {
            case OTP -> pick(slugs.otp(), slugs.otpEn(), locale);
            case ADMIN_INVITE -> pick(slugs.adminInvite(), slugs.adminInviteEn(), locale);
            case WELCOME -> pick(slugs.welcome(), slugs.welcomeEn(), locale);
            case TRAVELER_WELCOME -> pick(slugs.travelerWelcome(), slugs.travelerWelcomeEn(), locale);
            case PARCEL_ARRIVED -> pick(slugs.parcelArrived(), slugs.parcelArrivedEn(), locale);
            case DISPUTE_REVIEW, DISPUTE_DECISION -> pick(slugs.disputeNotification(), slugs.disputeNotificationEn(), locale);
            case CONTACT_NOTIFICATION -> pick(slugs.contactNotification(), slugs.contactNotificationEn(), locale);
            case AGENCY_REPORT_WARNING -> pick(slugs.agencyReportWarning(), slugs.agencyReportWarningEn(), locale);
            case PAYMENT_RECEIPT -> pick(slugs.paymentReceipt(), slugs.paymentReceiptEn(), locale);
            case PAYMENT_FAILED -> pick(slugs.paymentFailed(), slugs.paymentFailedEn(), locale);
            case INVOICE_DUE -> pick(slugs.invoiceDue(), slugs.invoiceDueEn(), locale);
            case SUBSCRIPTION_RENEWAL -> pick(slugs.subscriptionRenewal(), slugs.subscriptionRenewalEn(), locale);
            case CARD_EXPIRING -> pick(slugs.cardExpiring(), slugs.cardExpiringEn(), locale);
            case SUBSCRIPTION_CANCELED -> pick(slugs.subscriptionCanceled(), slugs.subscriptionCanceledEn(), locale);
            case REFUND_ISSUED -> pick(slugs.refundIssued(), slugs.refundIssuedEn(), locale);
            case CONNECT_ACTION_REQUIRED -> pick(slugs.connectActionRequired(), slugs.connectActionRequiredEn(), locale);
            case PAYOUT_SENT -> pick(slugs.payoutSent(), slugs.payoutSentEn(), locale);
            case PAYOUT_FAILED -> pick(slugs.payoutFailed(), slugs.payoutFailedEn(), locale);
        };
    }

    /**
     * Langue du slug réellement choisi. Si EN est demandé sans slug EN, le FR
     * configuré est utilisé ; si les deux slugs sont vides, le legacy reste en français.
     */
    public MailLocale resolveSendLocale(AzenceEmailEvent event, MailLocale requested) {
        MailLocale locale = requested == null ? MailLocale.FR : requested;
        if (locale == MailLocale.EN) {
            String english = englishSlug(event);
            if (english != null) {
                return MailLocale.EN;
            }
            return MailLocale.FR;
        }
        return MailLocale.FR;
    }

    public AzenceEmailLocale resolveSendLocale(AzenceEmailEvent event, AzenceEmailLocale requested) {
        MailLocale resolved = resolveSendLocale(event, toMailLocale(requested));
        return resolved == MailLocale.EN ? AzenceEmailLocale.EN : AzenceEmailLocale.FR;
    }

    private String englishSlug(AzenceEmailEvent event) {
        return switch (event) {
            case OTP -> emptyToNull(slugs.otpEn());
            case ADMIN_INVITE -> emptyToNull(slugs.adminInviteEn());
            case WELCOME -> emptyToNull(slugs.welcomeEn());
            case TRAVELER_WELCOME -> emptyToNull(slugs.travelerWelcomeEn());
            case PARCEL_ARRIVED -> emptyToNull(slugs.parcelArrivedEn());
            case DISPUTE_REVIEW, DISPUTE_DECISION -> emptyToNull(slugs.disputeNotificationEn());
            case CONTACT_NOTIFICATION -> emptyToNull(slugs.contactNotificationEn());
            case AGENCY_REPORT_WARNING -> emptyToNull(slugs.agencyReportWarningEn());
            case PAYMENT_RECEIPT -> emptyToNull(slugs.paymentReceiptEn());
            case PAYMENT_FAILED -> emptyToNull(slugs.paymentFailedEn());
            case INVOICE_DUE -> emptyToNull(slugs.invoiceDueEn());
            case SUBSCRIPTION_RENEWAL -> emptyToNull(slugs.subscriptionRenewalEn());
            case CARD_EXPIRING -> emptyToNull(slugs.cardExpiringEn());
            case SUBSCRIPTION_CANCELED -> emptyToNull(slugs.subscriptionCanceledEn());
            case REFUND_ISSUED -> emptyToNull(slugs.refundIssuedEn());
            case CONNECT_ACTION_REQUIRED -> emptyToNull(slugs.connectActionRequiredEn());
            case PAYOUT_SENT -> emptyToNull(slugs.payoutSentEn());
            case PAYOUT_FAILED -> emptyToNull(slugs.payoutFailedEn());
        };
    }

    private static String pick(String french, String english, MailLocale locale) {
        if (locale == MailLocale.EN) {
            String en = emptyToNull(english);
            if (en != null) {
                return en;
            }
        }
        return emptyToNull(french);
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static MailLocale toMailLocale(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN ? MailLocale.EN : MailLocale.FR;
    }
}
