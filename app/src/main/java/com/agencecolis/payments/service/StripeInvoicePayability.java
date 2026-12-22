package com.agencecolis.payments.service;

import com.stripe.model.Invoice;

public final class StripeInvoicePayability {

    private StripeInvoicePayability() {
    }

    public static boolean isPayableHostedInvoice(Invoice invoice) {
        if (invoice == null) {
            return false;
        }
        String status = invoice.getStatus() == null ? "" : invoice.getStatus().trim().toLowerCase();
        if (!status.equals("open") && !status.equals("past_due")) {
            return false;
        }
        long due = invoice.getAmountDue() == null ? 0L : invoice.getAmountDue();
        if (due <= 0) {
            return false;
        }
        String url = invoice.getHostedInvoiceUrl();
        return url != null && !url.isBlank();
    }
}