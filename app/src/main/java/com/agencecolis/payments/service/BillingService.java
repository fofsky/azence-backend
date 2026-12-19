package com.agencecolis.payments.service;

import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.Subscription;
import com.agencecolis.payments.domain.SubscriptionPlan;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.payments.web.dto.BillingHistoryItemResponse;
import com.agencecolis.payments.web.dto.CheckoutSessionResponse;
import com.agencecolis.payments.web.dto.PlanResponse;
import com.agencecolis.payments.web.dto.PortalSessionResponse;
import com.agencecolis.payments.web.dto.SubscriptionResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Invoice;
import com.stripe.model.InvoiceLineItem;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.SubscriptionListParams;
import com.stripe.param.billingportal.SessionCreateParams;
import com.stripe.param.checkout.SessionCreateParams.LineItem;
import com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData;
import com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData.ProductData;
import com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData.Recurring;
import com.stripe.param.checkout.SessionCreateParams.Mode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingService {

    private final StripeClient stripeClient;
    private final PaymentsProperties paymentsProperties;
    private final CustomerRepository customerRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PlanCatalogService planCatalogService;
    private final PromoService promoService;

    public List<PlanResponse> plans() {
        return planCatalogService.list();
    }

    @Transactional
    public CheckoutSessionResponse createCheckout(JwtPrincipal principal, String planCode, String promoCode) {
        requireProvider(principal);
        SubscriptionPlan plan = planCatalogService.requireEnabled(planCode);
        if (promoCode != null && !promoCode.isBlank()) {
            promoService.redeemIfNeeded(principal, promoCode);
        }
        Customer customer = ensureCustomer(principal);
        try {
            String normalizedPlan = planCode.trim().toUpperCase(Locale.ROOT);
            var builder = com.stripe.param.checkout.SessionCreateParams.builder()
                    .setMode(Mode.SUBSCRIPTION)
                    .setCustomer(customer.getStripeCustomerId())
                    .setSuccessUrl(paymentsProperties.successUrl())
                    .setCancelUrl(paymentsProperties.cancelUrl())
                    .setClientReferenceId(principal.id().toString())
                    .putMetadata("providerId", principal.id().toString())
                    .putMetadata("plan", normalizedPlan)
                    .setSubscriptionData(com.stripe.param.checkout.SessionCreateParams.SubscriptionData.builder()
                            .putMetadata("providerId", principal.id().toString())
                            .putMetadata("plan", normalizedPlan)
                            .build());

            LineItem.Builder lineItem = LineItem.builder().setQuantity(1L);
            if (plan.getStripePriceId() != null && !plan.getStripePriceId().isBlank()) {
                lineItem.setPrice(plan.getStripePriceId());
            } else {
                lineItem.setPriceData(PriceData.builder()
                        .setCurrency(plan.getCurrency().toLowerCase(Locale.ROOT))
                        .setUnitAmount(plan.getAmountCents())
                        .setRecurring(Recurring.builder()
                                .setInterval(Recurring.Interval.valueOf(plan.getInterval().toUpperCase(Locale.ROOT)))
                                .build())
                        .setProductData(ProductData.builder()
                                .setName("Agence Colis " + plan.getName())
                                .build())
                        .build());
            }
            builder.addLineItem(lineItem.build());
            promoService.applyToCheckout(
                    builder, principal.id(), plan.getCode(), plan.getInterval(), false);

            var session = stripeClient.checkout().sessions().create(builder.build());
            return new CheckoutSessionResponse(session.getId(), session.getUrl());
        } catch (StripeException | IllegalArgumentException ex) {
            throw new BadRequestException("Unable to create checkout session: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public PortalSessionResponse createPortal(JwtPrincipal principal) {
        requireProvider(principal);
        Customer customer = customerRepository.findByProviderId(principal.id())
                .orElseThrow(() -> new NotFoundException("Billing customer not found."));
        try {
            var session = stripeClient.billingPortal().sessions().create(SessionCreateParams.builder()
                    .setCustomer(customer.getStripeCustomerId())
                    .setReturnUrl(paymentsProperties.portalReturnUrl())
                    .build());
            return new PortalSessionResponse(session.getUrl());
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to create portal session: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<BillingHistoryItemResponse> history(JwtPrincipal principal) {
        requireProvider(principal);
        Customer customer = customerRepository.findByProviderId(principal.id()).orElse(null);
        if (customer == null) {
            return List.of();
        }
        try {
            var invoices = stripeClient.invoices().list(InvoiceListParams.builder()
                    .setCustomer(customer.getStripeCustomerId())
                    .setLimit(24L)
                    .addExpand("data.lines")
                    .build());
            List<BillingHistoryItemResponse> items = new ArrayList<>(invoices.getData().stream()
                    .map(BillingService::toHistoryItem)
                    .toList());
            subscriptionRepository.findFirstByCustomerIdOrderByRenewalAtDesc(customer.getId())
                    .ifPresent(subscription -> prependUpcoming(items, subscription));
            return items;
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to load billing history: " + ex.getMessage());
        }
    }

    @Transactional
    public SubscriptionResponse subscription(JwtPrincipal principal) {
        requireProvider(principal);
        Customer customer = customerRepository.findByProviderId(principal.id())
                .orElseThrow(() -> new NotFoundException("Billing customer not found."));
        Subscription local = subscriptionRepository.findFirstByCustomerIdOrderByRenewalAtDesc(customer.getId())
                .orElse(null);
        Subscription subscription = syncFromStripe(customer, local);
        if (subscription == null) {
            throw new NotFoundException("Subscription not found.");
        }
        if (isLiveStatus(subscription.getStatus())) {
            promoService.markSubscriptionApplied(principal.id());
        }
        return new SubscriptionResponse(
                subscription.getId(),
                subscription.getPlan(),
                subscription.getStatus(),
                subscription.getRenewalAt()
        );
    }

    private Customer ensureCustomer(JwtPrincipal principal) {
        return customerRepository.findByProviderId(principal.id()).orElseGet(() -> {
            try {
                var stripeCustomer = stripeClient.customers().create(CustomerCreateParams.builder()
                        .setEmail(principal.email())
                        .putMetadata("providerId", principal.id().toString())
                        .build());
                return customerRepository.save(new Customer(
                        UUID.randomUUID(),
                        principal.id(),
                        stripeCustomer.getId()
                ));
            } catch (StripeException ex) {
                throw new BadRequestException("Unable to create Stripe customer: " + ex.getMessage());
            }
        });
    }

    private Subscription syncFromStripe(Customer customer, Subscription local) {
        if (local != null && local.isRefunded()) {
            return local;
        }
        try {
            var stripeSubscriptions = stripeClient.subscriptions().list(SubscriptionListParams.builder()
                    .setCustomer(customer.getStripeCustomerId())
                    .setStatus(SubscriptionListParams.Status.ALL)
                    .setLimit(10L)
                    .addExpand("data.items.data.price")
                    .build());
            var live = stripeSubscriptions.getData().stream()
                    .filter(item -> isLiveStatus(item.getStatus()))
                    .findFirst()
                    .orElse(null);
            if (live == null) {
                boolean ended = stripeSubscriptions.getData().stream()
                        .anyMatch(item -> isEndedStatus(item.getStatus()));
                if (ended && local != null && isLiveStatus(local.getStatus())) {
                    local.update(local.getPlan(), "inactive", local.getRenewalAt());
                    return subscriptionRepository.save(local);
                }
                return local;
            }
            String plan = planFromStripe(live);
            Instant renewalAt = renewalFromStripe(live);
            if (local == null) {
                local = new Subscription(UUID.randomUUID(), customer.getId(), plan, "active", renewalAt, false);
            } else {
                local.update(plan, "active", renewalAt);
            }
            return subscriptionRepository.save(local);
        } catch (StripeException ex) {
            if (local != null) {
                return local;
            }
            throw new BadRequestException("Unable to read subscription: " + ex.getMessage());
        }
    }

    private static String planFromStripe(com.stripe.model.Subscription stripeSubscription) {
        if (stripeSubscription.getMetadata() != null) {
            String plan = stripeSubscription.getMetadata().get("plan");
            if (plan != null && !plan.isBlank()) {
                return plan.trim().toUpperCase(Locale.ROOT);
            }
        }
        if (stripeSubscription.getItems() != null && stripeSubscription.getItems().getData() != null) {
            for (var item : stripeSubscription.getItems().getData()) {
                String interval = null;
                if (item.getPrice() != null && item.getPrice().getRecurring() != null) {
                    interval = item.getPrice().getRecurring().getInterval();
                } else if (item.getPlan() != null) {
                    interval = item.getPlan().getInterval();
                }
                if (interval != null && interval.toLowerCase(Locale.ROOT).startsWith("year")) {
                    return "YEARLY";
                }
                if (interval != null && interval.toLowerCase(Locale.ROOT).startsWith("month")) {
                    return "MONTHLY";
                }
            }
        }
        return "MONTHLY";
    }

    private static Instant renewalFromStripe(com.stripe.model.Subscription stripeSubscription) {
        if (stripeSubscription.getItems() != null && stripeSubscription.getItems().getData() != null) {
            for (var item : stripeSubscription.getItems().getData()) {
                if (item.getCurrentPeriodEnd() != null) {
                    return Instant.ofEpochSecond(item.getCurrentPeriodEnd());
                }
            }
        }
        return Instant.now().plusSeconds(30L * 24 * 60 * 60);
    }

    private static boolean isLiveStatus(String status) {
        if (status == null) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return "active".equals(normalized) || "trialing".equals(normalized) || "past_due".equals(normalized);
    }

    /** Statut Stripe qui clôt l’abonnement. Une liste vide ne compte pas : le rechargement du portail ne doit pas l’effacer. */
    private static boolean isEndedStatus(String status) {
        if (status == null) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return "canceled".equals(normalized)
                || "unpaid".equals(normalized)
                || "incomplete_expired".equals(normalized);
    }

    private void prependUpcoming(List<BillingHistoryItemResponse> items, Subscription subscription) {
        Instant renewalAt = subscription.getRenewalAt();
        if (renewalAt == null || !renewalAt.isAfter(Instant.now())) {
            return;
        }
        boolean hasOpen = items.stream().anyMatch(item ->
                "open".equalsIgnoreCase(item.status()) || "draft".equalsIgnoreCase(item.status()));
        if (hasOpen) {
            return;
        }
        PlanResponse plan = planCatalogService.list().stream()
                .filter(item -> item.code().equalsIgnoreCase(subscription.getPlan()))
                .findFirst()
                .orElse(null);
        items.add(0, new BillingHistoryItemResponse(
                "upcoming",
                renewalAt,
                "Renouvellement prévu",
                planTitle(subscription.getPlan(), plan == null ? null : plan.name()),
                plan == null ? 0L : plan.amountCents(),
                plan == null ? "USD" : plan.currency(),
                "open"
        ));
    }

    private static BillingHistoryItemResponse toHistoryItem(Invoice invoice) {
        String status = invoice.getStatus() == null ? "open" : invoice.getStatus();
        long amount = "paid".equalsIgnoreCase(status)
                ? nz(invoice.getAmountPaid())
                : nz(invoice.getAmountDue() != null ? invoice.getAmountDue() : invoice.getTotal());
        Instant occurredAt = invoice.getCreated() == null
                ? Instant.now()
                : Instant.ofEpochSecond(invoice.getCreated());
        return new BillingHistoryItemResponse(
                invoice.getId(),
                occurredAt,
                labelFor(invoice.getBillingReason(), status),
                planNameFrom(invoice),
                amount,
                invoice.getCurrency() == null ? "USD" : invoice.getCurrency().toUpperCase(Locale.ROOT),
                status
        );
    }

    private static String labelFor(String billingReason, String status) {
        if ("open".equalsIgnoreCase(status) || "draft".equalsIgnoreCase(status)) {
            return "Renouvellement prévu";
        }
        if ("void".equalsIgnoreCase(status) || "uncollectible".equalsIgnoreCase(status)) {
            return "Facture annulée";
        }
        if (billingReason == null) {
            return "Paiement reçu";
        }
        return switch (billingReason) {
            case "subscription_create" -> "Abonnement activé";
            case "subscription_cycle" -> "Renouvellement";
            case "subscription_update" -> "Changement de forfait";
            default -> "Paiement reçu";
        };
    }

    private static String planNameFrom(Invoice invoice) {
        if (invoice.getLines() == null || invoice.getLines().getData() == null) {
            return "—";
        }
        return invoice.getLines().getData().stream()
                .map(InvoiceLineItem::getDescription)
                .filter(description -> description != null && !description.isBlank())
                .map(BillingService::prettyPlanName)
                .findFirst()
                .orElse("—");
    }

    private static String prettyPlanName(String description) {
        String normalized = description.toLowerCase(Locale.ROOT);
        if (normalized.contains("annuel") || normalized.contains("year")) {
            return "Annuel";
        }
        if (normalized.contains("mensuel") || normalized.contains("month")) {
            return "Mensuel";
        }
        return description.replace("Agence Colis ", "").trim();
    }

    private static String planTitle(String code, String fallbackName) {
        if (code != null && code.equalsIgnoreCase("YEARLY")) {
            return "Annuel";
        }
        if (code != null && code.equalsIgnoreCase("MONTHLY")) {
            return "Mensuel";
        }
        return fallbackName == null || fallbackName.isBlank() ? "—" : fallbackName;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    private static void requireProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
    }
}
