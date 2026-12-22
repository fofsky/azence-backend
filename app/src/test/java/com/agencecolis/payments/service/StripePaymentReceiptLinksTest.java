package com.agencecolis.payments.service;

import com.stripe.StripeClient;
import com.stripe.model.Charge;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.service.ChargeService;
import com.stripe.service.InvoiceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripePaymentReceiptLinksTest {

    @Mock
    private StripeClient stripeClient;

    @Test
    void usesChargeReceiptUrlWhenPresent() throws Exception {
        PaymentIntent intent = new PaymentIntent();
        intent.setId("pi_receipt");
        intent.setLatestCharge("ch_1");
        Charge charge = new Charge();
        charge.setReceiptUrl("https://pay.stripe.com/receipts/test");
        ChargeService charges = mock(ChargeService.class);
        when(stripeClient.charges()).thenReturn(charges);
        when(charges.retrieve("ch_1")).thenReturn(charge);

        StripePaymentReceiptLinks.ReceiptLink link = StripePaymentReceiptLinks.resolve(intent, stripeClient);

        assertThat(link.available()).isTrue();
        assertThat(link.url()).isEqualTo("https://pay.stripe.com/receipts/test");
        assertThat(link.source()).isEqualTo("charge.receipt_url");
        assertThat(link.url()).doesNotContain("portal");
    }

    @Test
    void usesHostedInvoiceUrlWhenReceiptMissingAndInvoiceLinked() throws Exception {
        PaymentIntent intent = new PaymentIntent();
        intent.setId("pi_invoice");
        intent.setLatestCharge("ch_2");
        intent.setMetadata(Map.of("invoiceId", "in_123"));
        Charge charge = new Charge();
        charge.setReceiptUrl("  ");
        ChargeService charges = mock(ChargeService.class);
        when(stripeClient.charges()).thenReturn(charges);
        when(charges.retrieve("ch_2")).thenReturn(charge);
        Invoice invoice = new Invoice();
        invoice.setHostedInvoiceUrl("https://invoice.stripe.com/i/hosted");
        InvoiceService invoices = mock(InvoiceService.class);
        when(stripeClient.invoices()).thenReturn(invoices);
        when(invoices.retrieve("in_123")).thenReturn(invoice);

        StripePaymentReceiptLinks.ReceiptLink link = StripePaymentReceiptLinks.resolve(intent, stripeClient);

        assertThat(link.available()).isTrue();
        assertThat(link.url()).isEqualTo("https://invoice.stripe.com/i/hosted");
        assertThat(link.source()).isEqualTo("hosted_invoice_url");
    }

    @Test
    void missingReceiptAndInvoiceYieldsUnavailableLink() throws Exception {
        PaymentIntent intent = new PaymentIntent();
        intent.setId("pi_none");
        intent.setLatestCharge("ch_3");
        Charge charge = new Charge();
        ChargeService charges = mock(ChargeService.class);
        when(stripeClient.charges()).thenReturn(charges);
        when(charges.retrieve("ch_3")).thenReturn(charge);

        StripePaymentReceiptLinks.ReceiptLink link = StripePaymentReceiptLinks.resolve(intent, stripeClient);

        assertThat(link.available()).isFalse();
        assertThat(link.url()).isEmpty();
        assertThat(link.source()).isEqualTo("none");
    }

    @Test
    void invoiceWithoutHostedUrlIsUnavailable() {
        Invoice invoice = new Invoice();
        invoice.setHostedInvoiceUrl(null);
        assertThat(StripePaymentReceiptLinks.fromInvoice(invoice).available()).isFalse();
    }
}
