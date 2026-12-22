package com.agencecolis.payments.service;

import com.agencecolis.payments.config.StripeProperties;
import com.agencecolis.payments.domain.Charge;
import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.StripeEvent;
import com.agencecolis.payments.domain.Subscription;
import com.agencecolis.payments.messaging.PaymentEventPublisher;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.StripeEventRepository;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.messaging.PaymentEvents;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Account;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Payout;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final StripeClient stripeClient;
    private final StripeProperties stripeProperties;
    private final StripeEventRepository stripeEventRepository;
    private final CustomerRepository customerRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final ConnectAccountRepository connectAccountRepository;
    private final ChargeRepository chargeRepository;
    private final PaymentEventPublisher eventPublisher;
    private final PromoService promoService;
    private final StripeWebhookEmailService stripeWebhookEmailService;

    @Transactional
    public void handle(String payload, String signatureHeader) {
        Event event = constructEvent(payload, signatureHeader);
        if (stripeEventRepository.existsById(event.getId())) {
            return;
        }
        StripeObject dataObject = event.getDataObjectDeserializer().getObject().orElse(null);
        String objectId = dataObject == null ? null : extractObjectId(dataObject);
        StripeEvent persisted = stripeEventRepository.save(new StripeEvent(
                event.getId(),
                event.getType(),
                Instant.now(),
                event.getLivemode(),
                objectId
        ));

        switch (event.getType()) {
            case "checkout.session.completed" -> {
                Session session = resolveCheckoutSession(event, dataObject);
                if (session != null) {
                    onCheckoutCompleted(session);
                } else {
                    log.warn("checkout.session.completed without session payload {}", event.getId());
                }
            }
            case "payment_intent.succeeded" -> {
                if (dataObject instanceof PaymentIntent intent) {
                    onPaymentIntentSucceeded(intent);
                    stripeWebhookEmailService.dispatchIfEnabled(event, dataObject, persisted);
                }
            }
            case "payment_intent.payment_failed" -> {
                if (dataObject instanceof PaymentIntent intent) {
                    onPaymentIntentFailed(intent);
                    stripeWebhookEmailService.dispatchIfEnabled(event, dataObject, persisted);
                }
            }
            case "account.updated" -> {
                if (dataObject instanceof Account account) {
                    onAccountUpdated(account);
                    stripeWebhookEmailService.dispatchIfEnabled(event, dataObject, persisted);
                }
            }
            case "invoice.paid", "invoice.payment_failed", "invoice.finalized", "invoice.upcoming" -> {
                if (dataObject instanceof Invoice invoice) {
                    stripeWebhookEmailService.dispatchIfEnabled(event, invoice, persisted);
                }
            }
            case "customer.subscription.trial_will_end", "customer.subscription.deleted" -> {
                if (dataObject instanceof com.stripe.model.Subscription subscription) {
                    stripeWebhookEmailService.dispatchIfEnabled(event, subscription, persisted);
                }
            }
            case "charge.refunded" -> {
                if (dataObject instanceof com.stripe.model.Charge charge) {
                    stripeWebhookEmailService.dispatchIfEnabled(event, charge, persisted);
                }
            }
            case "payout.paid", "payout.failed" -> {
                if (dataObject instanceof Payout payout) {
                    stripeWebhookEmailService.dispatchIfEnabled(event, payout, persisted);
                }
            }
            default -> log.debug("Ignoring Stripe event type {}", event.getType());
        }
    }

    private static String extractObjectId(StripeObject dataObject) {
        if (dataObject instanceof PaymentIntent intent) {
            return intent.getId();
        }
        if (dataObject instanceof Invoice invoice) {
            return invoice.getId();
        }
        if (dataObject instanceof Account account) {
            return account.getId();
        }
        if (dataObject instanceof com.stripe.model.Subscription subscription) {
            return subscription.getId();
        }
        if (dataObject instanceof com.stripe.model.Charge charge) {
            return charge.getId();
        }
        if (dataObject instanceof Payout payout) {
            return payout.getId();
        }
        if (dataObject instanceof Session session) {
            return session.getId();
        }
        return null;
    }

    private Event constructEvent(String payload, String signatureHeader) {
        String secret = stripeProperties.webhookSecret();
        try {
            if (secret == null || secret.isBlank()) {
                log.warn("Stripe webhook secret missing; accepting payload without signature verification");
                return stripeClient.constructEventWithoutVerification(payload);
            }
            return stripeClient.constructEvent(payload, signatureHeader, secret);
        } catch (SignatureVerificationException ex) {
            throw new BadRequestException("Invalid Stripe webhook signature.");
        } catch (RuntimeException ex) {
            throw new BadRequestException("Unable to parse Stripe webhook: " + ex.getMessage());
        }
    }

    private Session resolveCheckoutSession(Event event, StripeObject dataObject) {
        if (dataObject instanceof Session session) {
            return session;
        }
        try {
            StripeObject unsafe = event.getDataObjectDeserializer().deserializeUnsafe();
            if (unsafe instanceof Session session) {
                return session;
            }
        } catch (Exception ignored) {
        }
        try {
            String sessionId = checkoutSessionId(event.getDataObjectDeserializer().getRawJson());
            if (sessionId == null) {
                return null;
            }
            return stripeClient.checkout().sessions().retrieve(sessionId);
        } catch (Exception ex) {
            log.warn("Unable to resolve checkout session {}: {}", event.getId(), ex.getMessage());
            return null;
        }
    }

    private static String checkoutSessionId(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return null;
        }
        int key = rawJson.indexOf("\"id\"");
        if (key < 0) {
            return null;
        }
        int firstQuote = rawJson.indexOf('"', rawJson.indexOf(':', key) + 1);
        int secondQuote = firstQuote < 0 ? -1 : rawJson.indexOf('"', firstQuote + 1);
        if (firstQuote < 0 || secondQuote < 0) {
            return null;
        }
        String id = rawJson.substring(firstQuote + 1, secondQuote);
        return id.startsWith("cs_") ? id : null;
    }

    private void onCheckoutCompleted(Session session) {
        Map<String, String> metadata = session.getMetadata();
        if (metadata == null || !metadata.containsKey("providerId") || !metadata.containsKey("plan")) {
            return;
        }
        UUID providerId = UUID.fromString(metadata.get("providerId"));
        String plan = metadata.get("plan");
        Customer customer = customerRepository.findByProviderId(providerId)
                .or(() -> session.getCustomer() == null
                        ? java.util.Optional.empty()
                        : customerRepository.findByStripeCustomerId(session.getCustomer()))
                .orElse(null);
        if (customer == null) {
            log.warn("Checkout completed without local customer for provider {}", providerId);
            return;
        }
        final UUID customerId = customer.getId();
        Subscription subscription = subscriptionRepository
                .findFirstByCustomerIdOrderByRenewalAtDesc(customerId)
                .orElseGet(() -> new Subscription(
                        UUID.randomUUID(),
                        customerId,
                        plan,
                        "active",
                        renewalFor(plan),
                        false
                ));
        subscription.update(plan, "active", renewalFor(plan));
        subscriptionRepository.save(subscription);
        promoService.markSubscriptionApplied(providerId);
        eventPublisher.subscriptionUpdated(new PaymentEvents.SubscriptionUpdated(
                subscription.getId(),
                providerId,
                subscription.getPlan(),
                subscription.getStatus()
        ));
    }

    private void onPaymentIntentSucceeded(PaymentIntent intent) {
        Charge charge = chargeRepository.findByStripePaymentIntentId(intent.getId()).orElseGet(() -> {
            if (intent.getMetadata() == null || !intent.getMetadata().containsKey("chargeId")) {
                return null;
            }
            return chargeRepository.findById(UUID.fromString(intent.getMetadata().get("chargeId"))).orElse(null);
        });
        if (charge == null) {
            return;
        }
        charge.updateStatus("succeeded");
        if (charge.getProviderId() != null) {
            promoService.consumeFeeWaiver(charge.getProviderId());
        }
        eventPublisher.chargeSucceeded(new PaymentEvents.ChargeSucceeded(
                charge.getId(),
                charge.getRequestId(),
                charge.getProviderId(),
                charge.getAmountCents(),
                charge.getCurrency(),
                charge.getStripePaymentIntentId()
        ));
    }

    private void onPaymentIntentFailed(PaymentIntent intent) {
        chargeRepository.findByStripePaymentIntentId(intent.getId())
                .ifPresent(charge -> charge.updateStatus("failed"));
    }

    private void onAccountUpdated(Account account) {
        connectAccountRepository.findByStripeAccountId(account.getId()).ifPresent(connect -> {
            String previous = connect.getStatus();
            String status = "pending";
            if (Boolean.TRUE.equals(account.getChargesEnabled()) && Boolean.TRUE.equals(account.getPayoutsEnabled())) {
                status = "active";
            } else if (Boolean.TRUE.equals(account.getDetailsSubmitted())) {
                status = "restricted";
            }
            connect.updateStatus(status);
            if (!"active".equalsIgnoreCase(previous) && "active".equals(status)) {
                promoService.grantOnFirstConnect(connect.getProviderId());
            }
        });
    }

    private static Instant renewalFor(String plan) {
        String code = plan == null ? "" : plan.trim().toUpperCase(Locale.ROOT);
        if (code.equals("YEARLY") || code.equals("YEAR") || code.equals("ANNUAL")) {
            return Instant.now().plus(365, ChronoUnit.DAYS);
        }
        return Instant.now().plus(30, ChronoUnit.DAYS);
    }
}