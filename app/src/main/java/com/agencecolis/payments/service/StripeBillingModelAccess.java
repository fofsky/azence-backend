package com.agencecolis.payments.service;

import com.stripe.model.Invoice;
import com.stripe.model.InvoicePayment;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;

import java.util.List;

/**
 * Accès compat stripe-java 34 (champs Invoice/Subscription déplacés vers payments et items).
 */
public final class StripeBillingModelAccess {

    private StripeBillingModelAccess() {
    }

    public static String firstPaymentIntentId(Invoice invoice) {
        if (invoice == null || invoice.getPayments() == null || invoice.getPayments().getData() == null) {
            return null;
        }
        for (InvoicePayment invoicePayment : invoice.getPayments().getData()) {
            if (invoicePayment.getPayment() == null) {
                continue;
            }
            String paymentIntentId = invoicePayment.getPayment().getPaymentIntent();
            if (paymentIntentId != null && !paymentIntentId.isBlank()) {
                return paymentIntentId;
            }
        }
        return null;
    }

    public static String subscriptionId(Invoice invoice) {
        if (invoice == null || invoice.getParent() == null || invoice.getParent().getSubscriptionDetails() == null) {
            return null;
        }
        return invoice.getParent().getSubscriptionDetails().getSubscription();
    }

    public static Long currentPeriodEnd(Subscription subscription) {
        if (subscription == null || subscription.getItems() == null) {
            return null;
        }
        List<SubscriptionItem> items = subscription.getItems().getData();
        if (items == null || items.isEmpty()) {
            return null;
        }
        return items.getFirst().getCurrentPeriodEnd();
    }

    /**
     * Paiement d'abonnement ou de facture : le mail canonique passe par invoice.* ; ignorer le PI associé.
     */
    public static boolean paymentIntentHandledByInvoice(PaymentIntent intent) {
        if (intent == null) {
            return false;
        }
        if (intent.getMetadata() != null && intent.getMetadata().containsKey("invoiceId")) {
            return true;
        }
        String paymentRecord = intent.getPaymentRecord();
        return paymentRecord != null && !paymentRecord.isBlank();
    }
}