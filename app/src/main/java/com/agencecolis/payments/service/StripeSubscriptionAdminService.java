package com.agencecolis.payments.service;

import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.Subscription;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Invoice;
import com.stripe.model.InvoicePayment;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.InvoicePaymentListParams;
import com.stripe.param.InvoiceRetrieveParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.SubscriptionListParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StripeSubscriptionAdminService {

    private final StripeClient stripeClient;
    private final SubscriptionRepository subscriptionRepository;
    private final StripePaymentCardService stripePaymentCardService;

    public Optional<StripePaymentCardService.Card> paymentCardForPeriod(
            Customer customer,
            LocalDate periodStart,
            LocalDate periodEnd
    ) {
        if (customer == null) {
            return Optional.empty();
        }
        if (periodStart == null || periodEnd == null || periodEnd.isBefore(periodStart)) {
            return Optional.empty();
        }
        try {
            var stripeSubscriptions = stripeClient.subscriptions().list(SubscriptionListParams.builder()
                    .setCustomer(customer.getStripeCustomerId())
                    .setStatus(SubscriptionListParams.Status.ALL)
                    .setLimit(20L)
                    .build());
            var stripeSub = stripeSubscriptions.getData().stream()
                    .filter(item -> isLive(item.getStatus()))
                    .findFirst()
                    .orElse(stripeSubscriptions.getData().isEmpty()
                            ? null
                            : stripeSubscriptions.getData().getFirst());
            if (stripeSub == null) {
                return Optional.empty();
            }
            Invoice invoice = latestPaidInvoiceForPeriod(stripeSub.getId(), periodStart, periodEnd);
            PaymentRef paymentRef = resolvePaymentRef(invoice);
            if (paymentRef.paymentIntentId() != null) {
                return stripePaymentCardService.fromPaymentIntentId(paymentRef.paymentIntentId());
            }
            if (paymentRef.chargeId() != null) {
                return stripePaymentCardService.fromStripeChargeId(paymentRef.chargeId());
            }
            return Optional.empty();
        } catch (StripeException | RuntimeException ignored) {
            return Optional.empty();
        }
    }

    @Transactional
    public void refundAndCancel(Customer customer, Subscription local, LocalDate periodStart, LocalDate periodEnd) {
        if (customer == null) {
            throw new BadRequestException("This provider has no Stripe billing customer.");
        }
        if (local.isRefunded()) {
            throw new BadRequestException("Stripe subscription already refunded.");
        }
        if (periodStart == null || periodEnd == null || periodEnd.isBefore(periodStart)) {
            throw new BadRequestException("Subscription period dates are invalid.");
        }
        try {
            var stripeSubscriptions = stripeClient.subscriptions().list(SubscriptionListParams.builder()
                    .setCustomer(customer.getStripeCustomerId())
                    .setStatus(SubscriptionListParams.Status.ALL)
                    .setLimit(20L)
                    .build());
            var stripeSub = stripeSubscriptions.getData().stream()
                    .filter(item -> isLive(item.getStatus()))
                    .findFirst()
                    .orElse(stripeSubscriptions.getData().isEmpty()
                            ? null
                            : stripeSubscriptions.getData().getFirst());
            if (stripeSub == null) {
                throw new BadRequestException("No Stripe subscription found for this provider.");
            }
            Invoice invoice = latestPaidInvoiceForPeriod(stripeSub.getId(), periodStart, periodEnd);
            assertPaymentCollected(invoice);
            refundInvoice(invoice);
            if (isLive(stripeSub.getStatus())) {
                stripeClient.subscriptions().cancel(stripeSub.getId());
            }
            local.markRefunded();
            subscriptionRepository.save(local);
        } catch (StripeException ex) {
            throw new BadRequestException("Stripe refund failed: " + ex.getMessage());
        }
    }

    private static void assertPaymentCollected(Invoice invoice) {
        long paid = invoice.getAmountPaid() == null ? 0L : invoice.getAmountPaid();
        if (paid <= 0L) {
            throw new BadRequestException("No Stripe payment was collected for this subscription period.");
        }
    }

    private Invoice latestPaidInvoiceForPeriod(
            String stripeSubscriptionId,
            LocalDate periodStart,
            LocalDate periodEnd
    ) throws StripeException {
        var invoices = stripeClient.invoices().list(InvoiceListParams.builder()
                .setSubscription(stripeSubscriptionId)
                .setLimit(24L)
                .build());
        return invoices.getData().stream()
                .filter(item -> "paid".equalsIgnoreCase(item.getStatus()))
                .filter(item -> invoiceCoversPeriod(item, periodStart, periodEnd))
                .max(Comparator.comparing(Invoice::getCreated))
                .orElseThrow(() -> new BadRequestException(
                        "No paid Stripe invoice found for this subscription month."));
    }

    private static boolean invoiceCoversPeriod(Invoice invoice, LocalDate periodStart, LocalDate periodEnd) {
        LocalDate invoiceStart = epochDay(invoice.getPeriodStart());
        LocalDate invoiceEnd = epochDay(invoice.getPeriodEnd());
        if (invoiceStart == null || invoiceEnd == null) {
            return true;
        }
        return !invoiceEnd.isBefore(periodStart) && !invoiceStart.isAfter(periodEnd);
    }

    private static LocalDate epochDay(Long epochSeconds) {
        if (epochSeconds == null) {
            return null;
        }
        return LocalDate.ofInstant(java.time.Instant.ofEpochSecond(epochSeconds), ZoneOffset.UTC);
    }

    private void refundInvoice(Invoice invoice) throws StripeException {
        PaymentRef paymentRef = resolvePaymentRef(invoice);
        if (paymentRef.paymentIntentId() != null) {
            stripeClient.refunds().create(RefundCreateParams.builder()
                    .setPaymentIntent(paymentRef.paymentIntentId())
                    .build());
            return;
        }
        if (paymentRef.chargeId() != null) {
            stripeClient.refunds().create(RefundCreateParams.builder()
                    .setCharge(paymentRef.chargeId())
                    .build());
            return;
        }
        throw new BadRequestException("No payment found on the latest paid invoice.");
    }

    private PaymentRef resolvePaymentRef(Invoice invoice) throws StripeException {
        PaymentRef fromList = paymentRefFromInvoicePayments(invoice.getId());
        if (fromList.hasTarget()) {
            return fromList;
        }
        Invoice expanded = stripeClient.invoices().retrieve(
                invoice.getId(),
                InvoiceRetrieveParams.builder().addExpand("payments.data.payment").build()
        );
        if (expanded.getPayments() == null || expanded.getPayments().getData() == null) {
            return new PaymentRef(null, null);
        }
        for (InvoicePayment row : expanded.getPayments().getData()) {
            PaymentRef ref = paymentRefFromRow(row);
            if (ref.hasTarget()) {
                return ref;
            }
        }
        return new PaymentRef(null, null);
    }

    private PaymentRef paymentRefFromInvoicePayments(String invoiceId) throws StripeException {
        var payments = stripeClient.invoicePayments().list(InvoicePaymentListParams.builder()
                .setInvoice(invoiceId)
                .setLimit(20L)
                .addExpand("data.payment")
                .build());
        for (InvoicePayment row : payments.getData()) {
            if (row.getStatus() != null && !"paid".equalsIgnoreCase(row.getStatus())) {
                continue;
            }
            PaymentRef ref = paymentRefFromRow(row);
            if (ref.hasTarget()) {
                return ref;
            }
        }
        return new PaymentRef(null, null);
    }

    private static PaymentRef paymentRefFromRow(InvoicePayment row) {
        if (row == null || row.getPayment() == null) {
            return new PaymentRef(null, null);
        }
        InvoicePayment.Payment payment = row.getPayment();
        String type = payment.getType();
        if ("payment_intent".equals(type)) {
            String paymentIntent = payment.getPaymentIntent();
            if (paymentIntent != null && !paymentIntent.isBlank()) {
                return new PaymentRef(paymentIntent, null);
            }
        }
        if ("charge".equals(type)) {
            String charge = payment.getCharge();
            if (charge != null && !charge.isBlank()) {
                return new PaymentRef(null, charge);
            }
        }
        return new PaymentRef(null, null);
    }

    private record PaymentRef(String paymentIntentId, String chargeId) {
        private boolean hasTarget() {
            return (paymentIntentId != null && !paymentIntentId.isBlank())
                    || (chargeId != null && !chargeId.isBlank());
        }
    }

    private static boolean isLive(String status) {
        if (status == null) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return "active".equals(normalized)
                || "trialing".equals(normalized)
                || "past_due".equals(normalized);
    }
}