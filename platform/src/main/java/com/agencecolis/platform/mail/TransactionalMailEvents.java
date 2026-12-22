package com.agencecolis.platform.mail;

/**
 * Noms d'événements du port mail. Alignés sur le registre interne notification.
 */
public final class TransactionalMailEvents {

    public static final String OTP = "OTP";
    public static final String ADMIN_INVITE = "ADMIN_INVITE";
    public static final String WELCOME = "WELCOME";
    public static final String TRAVELER_WELCOME = "TRAVELER_WELCOME";
    public static final String PARCEL_ARRIVED = "PARCEL_ARRIVED";
    public static final String DISPUTE_REVIEW = "DISPUTE_REVIEW";
    public static final String DISPUTE_DECISION = "DISPUTE_DECISION";
    public static final String CONTACT_NOTIFICATION = "CONTACT_NOTIFICATION";
    public static final String AGENCY_REPORT_WARNING = "AGENCY_REPORT_WARNING";
    public static final String PAYMENT_RECEIPT = "PAYMENT_RECEIPT";
    public static final String PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String INVOICE_DUE = "INVOICE_DUE";
    public static final String SUBSCRIPTION_RENEWAL = "SUBSCRIPTION_RENEWAL";
    public static final String CARD_EXPIRING = "CARD_EXPIRING";
    public static final String SUBSCRIPTION_CANCELED = "SUBSCRIPTION_CANCELED";
    public static final String REFUND_ISSUED = "REFUND_ISSUED";
    public static final String CONNECT_ACTION_REQUIRED = "CONNECT_ACTION_REQUIRED";
    public static final String PAYOUT_SENT = "PAYOUT_SENT";
    public static final String PAYOUT_FAILED = "PAYOUT_FAILED";

    private TransactionalMailEvents() {
    }
}
