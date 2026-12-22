package com.agencecolis.payments.service;

import com.stripe.model.PaymentIntent;

import java.util.Map;

/**
 * Reçu AZENCE sur payment_intent.succeeded uniquement pour un paiement agence client explicite.
 * <p>
 * Exclus : colis ({@code chargeId} + {@code requestId} dans metadata), factures abonnement
 * ({@link StripeBillingModelAccess#paymentIntentHandledByInvoice}), montant nul, sans destinataire agence.
 */
public final class StripeCustomerReceiptPolicy {

    private StripeCustomerReceiptPolicy() {
    }

    public static boolean shouldSendCustomerReceipt(PaymentIntent intent, boolean hasProviderRecipient) {
        if (intent == null || !hasProviderRecipient) {
            return false;
        }
        if (StripeBillingModelAccess.paymentIntentHandledByInvoice(intent)) {
            return false;
        }
        Map<String, String> metadata = intent.getMetadata();
        if (metadata != null) {
            if (metadata.containsKey("chargeId")) {
                return false;
            }
            if (metadata.containsKey("requestId")) {
                return false;
            }
        }
        Long amount = intent.getAmount();
        return amount != null && amount > 0;
    }
}