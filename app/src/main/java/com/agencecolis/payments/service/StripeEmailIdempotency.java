package com.agencecolis.payments.service;

import java.util.UUID;

/**
 * Clés métier stables pour éviter les doublons entre webhooks Stripe distincts.
 */
public final class StripeEmailIdempotency {

    private StripeEmailIdempotency() {
    }

    public static String paymentReceiptForInvoice(String invoiceId, UUID providerId) {
        return "stripe:biz:payment_receipt:invoice:" + invoiceId + ":provider:" + providerId;
    }

    public static String paymentReceiptForPaymentIntent(String paymentIntentId, UUID providerId) {
        return "stripe:biz:payment_receipt:pi:" + paymentIntentId + ":provider:" + providerId;
    }

    public static String paymentFailedForPaymentIntent(String paymentIntentId, UUID providerId) {
        return "stripe:biz:payment_failed:pi:" + paymentIntentId + ":provider:" + providerId;
    }

    public static String invoiceDue(String invoiceId, UUID providerId) {
        return "stripe:biz:invoice_due:" + invoiceId + ":provider:" + providerId;
    }

  /** Une seule notice par abonnement et échéance (renouvellement ou fin d'essai). */
    public static String subscriptionNotice(String subscriptionId, long anchorEpochSeconds, UUID providerId) {
        return "stripe:biz:subscription_notice:sub:" + subscriptionId + ":at:" + anchorEpochSeconds + ":provider:" + providerId;
    }

    public static String subscriptionCanceled(String subscriptionId, UUID providerId) {
        return "stripe:biz:subscription_canceled:sub:" + subscriptionId + ":provider:" + providerId;
    }

    public static String payout(String payoutId, UUID providerId) {
        return "stripe:biz:payout:" + payoutId + ":provider:" + providerId;
    }
}