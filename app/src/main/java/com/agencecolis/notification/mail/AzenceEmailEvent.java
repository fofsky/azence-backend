package com.agencecolis.notification.mail;

/**
 * Registre central des événements e-mail AZENCE. Les slugs Envoy sont résolus via {@link EnvoyTemplateRegistry}.
 */
public enum AzenceEmailEvent {
    OTP("password-reset-otp", "otp"),
    ADMIN_INVITE("admin-invite", "admin_invite"),
    WELCOME("welcome", "welcome"),
    TRAVELER_WELCOME("welcome", "traveler_welcome"),
    PARCEL_ARRIVED("parcel-arrived", "parcel_arrived"),
    DISPUTE_REVIEW("dispute-azence-review", "dispute_review"),
    DISPUTE_DECISION("dispute-azence-decision", "dispute_decision"),
    CONTACT_NOTIFICATION("contact-lead", "contact_notification"),
    AGENCY_REPORT_WARNING("agency-report-warning", "agency_report_warning"),
    PAYMENT_RECEIPT("stripe-payment-receipt", "payment_receipt"),
    PAYMENT_FAILED("stripe-payment-failed", "payment_failed"),
    INVOICE_DUE("stripe-invoice-due", "invoice_due"),
    SUBSCRIPTION_RENEWAL("stripe-subscription-renewal", "subscription_renewal"),
    CARD_EXPIRING("stripe-card-expiring", "card_expiring"),
    SUBSCRIPTION_CANCELED("stripe-subscription-canceled", "subscription_canceled"),
    REFUND_ISSUED("stripe-refund-issued", "refund_issued"),
    CONNECT_ACTION_REQUIRED("stripe-connect-action-required", "connect_action_required"),
    PAYOUT_SENT("stripe-payout-sent", "payout_sent"),
    PAYOUT_FAILED("stripe-payout-failed", "payout_failed");

    private final String internalTemplate;
    private final String tagEvent;

    AzenceEmailEvent(String internalTemplate, String tagEvent) {
        this.internalTemplate = internalTemplate;
        this.tagEvent = tagEvent;
    }

    public String internalTemplate() {
        return internalTemplate;
    }

    public String tagEvent() {
        return tagEvent;
    }
}