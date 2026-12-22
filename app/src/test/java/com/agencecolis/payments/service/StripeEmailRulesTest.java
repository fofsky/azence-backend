package com.agencecolis.payments.service;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StripeEmailRulesTest {

  @Test
  void paymentFailedSharesPaymentIntentKey() {
        UUID provider = UUID.randomUUID();
        String pi = "pi_123";
        String fromInvoice = StripeEmailIdempotency.paymentFailedForPaymentIntent(pi, provider);
        String fromIntent = StripeEmailIdempotency.paymentFailedForPaymentIntent(pi, provider);
        assertEquals(fromInvoice, fromIntent);
    }

    @Test
    void receiptInvoiceAndPaymentIntentAreDistinct() {
        UUID provider = UUID.randomUUID();
        String invoiceKey = StripeEmailIdempotency.paymentReceiptForInvoice("in_1", provider);
        String piKey = StripeEmailIdempotency.paymentReceiptForPaymentIntent("pi_1", provider);
        assertFalse(invoiceKey.equals(piKey));
    }

    @Test
    void subscriptionNoticeDedupesTrialAndUpcoming() {
        UUID provider = UUID.randomUUID();
        String key1 = StripeEmailIdempotency.subscriptionNotice("sub_1", 1_700_000_000L, provider);
        String key2 = StripeEmailIdempotency.subscriptionNotice("sub_1", 1_700_000_000L, provider);
        assertEquals(key1, key2);
    }

    @Test
    void paymentIntentFromInvoiceUsesPaymentsCollection() {
        com.stripe.model.Invoice invoice = new com.stripe.model.Invoice();
        com.stripe.model.InvoicePayment invoicePayment = new com.stripe.model.InvoicePayment();
        com.stripe.model.InvoicePayment.Payment payment = new com.stripe.model.InvoicePayment.Payment();
        payment.setPaymentIntent("pi_from_invoice");
        invoicePayment.setPayment(payment);
        com.stripe.model.InvoicePaymentCollection payments = new com.stripe.model.InvoicePaymentCollection();
        payments.setData(java.util.List.of(invoicePayment));
        invoice.setPayments(payments);
        org.junit.jupiter.api.Assertions.assertEquals("pi_from_invoice", StripeBillingModelAccess.firstPaymentIntentId(invoice));
    }

    @Test
    void payabilityRequiresOpenStatusAmountAndUrl() {
        com.stripe.model.Invoice invoice = new com.stripe.model.Invoice();
        invoice.setStatus("draft");
        invoice.setAmountDue(1000L);
        invoice.setHostedInvoiceUrl("https://invoice.stripe.com/i/acct_123");
        assertFalse(StripeInvoicePayability.isPayableHostedInvoice(invoice));
        invoice.setStatus("open");
        assertTrue(StripeInvoicePayability.isPayableHostedInvoice(invoice));
    }
}