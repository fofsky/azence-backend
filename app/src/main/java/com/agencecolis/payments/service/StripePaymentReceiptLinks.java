package com.agencecolis.payments.service;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Charge;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import lombok.extern.slf4j.Slf4j;

/**
 * Lien de reçu PaymentIntent : {@code charge.receipt_url}, sinon
 * {@code hosted_invoice_url} si une facture est liée. Jamais le portail client.
 * Un lien vide n'est pas envoyé.
 */
@Slf4j
public final class StripePaymentReceiptLinks {

    private StripePaymentReceiptLinks() {
    }

    public record ReceiptLink(String url, String source) {
        public boolean available() {
            return url != null && !url.isBlank();
        }
    }

    public static ReceiptLink resolve(PaymentIntent intent, StripeClient stripeClient) {
        if (intent == null) {
            return missing();
        }
        String receiptUrl = receiptUrlFromCharge(intent, stripeClient);
        if (receiptUrl != null) {
            return new ReceiptLink(receiptUrl, "charge.receipt_url");
        }
        String hostedInvoice = hostedInvoiceUrl(intent, stripeClient);
        if (hostedInvoice != null) {
            return new ReceiptLink(hostedInvoice, "hosted_invoice_url");
        }
        return missing();
    }

    public static ReceiptLink fromInvoice(Invoice invoice) {
        if (invoice == null) {
            return missing();
        }
        String hosted = trimToNull(invoice.getHostedInvoiceUrl());
        if (hosted != null) {
            return new ReceiptLink(hosted, "hosted_invoice_url");
        }
        return missing();
    }

    private static String receiptUrlFromCharge(PaymentIntent intent, StripeClient stripeClient) {
        Charge expanded = intent.getLatestChargeObject();
        if (expanded != null) {
            String url = trimToNull(expanded.getReceiptUrl());
            if (url != null) {
                return url;
            }
        }
        String chargeId = intent.getLatestCharge();
        if (chargeId == null || chargeId.isBlank() || stripeClient == null) {
            return null;
        }
        try {
            Charge charge = stripeClient.charges().retrieve(chargeId);
            return charge == null ? null : trimToNull(charge.getReceiptUrl());
        } catch (StripeException ex) {
            log.warn("Could not load Stripe receipt URL for payment intent {}", intent.getId());
            return null;
        }
    }

    private static String hostedInvoiceUrl(PaymentIntent intent, StripeClient stripeClient) {
        String invoiceId = invoiceId(intent);
        if (invoiceId == null || stripeClient == null) {
            return null;
        }
        try {
            Invoice invoice = stripeClient.invoices().retrieve(invoiceId);
            return invoice == null ? null : trimToNull(invoice.getHostedInvoiceUrl());
        } catch (StripeException ex) {
            log.warn("Could not load hosted invoice URL for payment intent {}", intent.getId());
            return null;
        }
    }

    private static String invoiceId(PaymentIntent intent) {
        if (intent.getMetadata() == null) {
            return null;
        }
        return trimToNull(intent.getMetadata().get("invoiceId"));
    }

    private static ReceiptLink missing() {
        return new ReceiptLink("", "none");
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
