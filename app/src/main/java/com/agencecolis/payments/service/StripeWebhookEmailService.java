package com.agencecolis.payments.service;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.StripeEvent;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.MailLocaleResolver;
import com.agencecolis.platform.mail.MailVariableFormatter;
import com.agencecolis.platform.mail.StripeMailRuntime;
import com.agencecolis.platform.mail.TransactionalMailCommand;
import com.agencecolis.platform.mail.TransactionalMailEvents;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.stripe.StripeClient;
import com.stripe.model.Account;
import com.stripe.model.Charge;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Payout;
import com.stripe.model.Refund;
import com.stripe.model.StripeObject;
import com.stripe.model.Subscription;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeWebhookEmailService {

    private final TransactionalMailPort transactionalMailPort;
    private final StripeMailRuntime stripeMailRuntime;
    private final PaymentsProperties paymentsProperties;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ConnectService connectService;
    private final ConnectAccountRepository connectAccountRepository;
    private final StripeClient stripeClient;

    /**
     * Canonique : invoice.paid pour abonnements ; payment_intent.succeeded ignoré si metadata chargeId d'un colis
     * (reçu colis géré séparément si activé plus tard).
     */
    public void dispatchIfEnabled(Event stripeEvent, StripeObject dataObject, StripeEvent persisted) {
        if (!stripeMailRuntime.stripeEmailsEnabled()) {
            persisted.markEmailSkipped();
            return;
        }
        if (!stripeMailUrlsAllowed()) {
            persisted.markEmailFailed();
            return;
        }
        try {
            MailOutcome outcome = switch (stripeEvent.getType()) {
                case "invoice.paid" -> dataObject instanceof Invoice invoice
                        ? handleInvoicePaid(stripeEvent, invoice) : MailOutcome.NOT_APPLICABLE;
                case "invoice.payment_failed" -> dataObject instanceof Invoice invoice && handleInvoiceFailed(stripeEvent, invoice)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "invoice.finalized" -> dataObject instanceof Invoice invoice && handleInvoiceDue(stripeEvent, invoice)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "invoice.upcoming" -> dataObject instanceof Invoice invoice && handleSubscriptionRenewal(stripeEvent, invoice, false)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "customer.subscription.trial_will_end" -> handleTrialWillEnd(stripeEvent, dataObject)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "customer.subscription.deleted" -> dataObject instanceof Subscription sub && handleSubscriptionCanceled(stripeEvent, sub)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "charge.refunded" -> dataObject instanceof Charge charge && handleRefund(stripeEvent, charge)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "account.updated" -> dataObject instanceof Account account && handleConnectAction(stripeEvent, account)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "payout.paid" -> dataObject instanceof Payout payout && handlePayout(stripeEvent, payout, true)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "payout.failed" -> dataObject instanceof Payout payout && handlePayout(stripeEvent, payout, false)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "payment_intent.payment_failed" -> dataObject instanceof PaymentIntent intent && handlePaymentIntentFailed(stripeEvent, intent)
                        ? MailOutcome.SENT : MailOutcome.NOT_APPLICABLE;
                case "payment_intent.succeeded" -> dataObject instanceof PaymentIntent intent
                        ? handlePaymentIntentSucceeded(stripeEvent, intent) : MailOutcome.NOT_APPLICABLE;
                default -> MailOutcome.NOT_APPLICABLE;
            };
            switch (outcome) {
                case SENT -> persisted.markEmailSent();
                case NO_RECEIPT -> {
                    persisted.markEmailNoReceipt();
                    log.info("Stripe receipt mail skipped event={} reason=no_receipt_url", stripeEvent.getId());
                }
                case NOT_APPLICABLE -> persisted.markEmailNotApplicable();
            }
        } catch (RuntimeException ex) {
            persisted.markEmailFailed();
            log.error("Stripe Envoy email failed for {}: {}", stripeEvent.getId(), ex.getMessage());
        }
    }

    private MailOutcome handleInvoicePaid(Event event, Invoice invoice) {
        Recipient recipient = providerRecipient(invoice.getCustomer(), invoice.getMetadata());
        if (recipient == null) {
            return MailOutcome.NOT_APPLICABLE;
        }
        StripePaymentReceiptLinks.ReceiptLink receipt = StripePaymentReceiptLinks.fromInvoice(invoice);
        if (!receipt.available()) {
            return MailOutcome.NO_RECEIPT;
        }
        long amount = invoice.getAmountPaid() == null ? 0L : invoice.getAmountPaid();
        String currency = invoice.getCurrency() == null ? "usd" : invoice.getCurrency();
        MailLocale locale = sendLocale(TransactionalMailEvents.PAYMENT_RECEIPT);
        Instant paidAt = invoice.getStatusTransitions() != null && invoice.getStatusTransitions().getPaidAt() != null
                ? Instant.ofEpochSecond(invoice.getStatusTransitions().getPaidAt())
                : Instant.now();
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.PAYMENT_RECEIPT, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("description", MailVariableFormatter.textOrEmpty(invoice.getDescription()))
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .variable("date_paiement", MailVariableFormatter.formatInstant(paidAt, ZoneId.of("UTC"), locale))
                .variable("reference_paiement", MailVariableFormatter.textOrEmpty(invoice.getNumber()))
                .variable("lien_recu", receipt.url())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(StripeEmailIdempotency.paymentReceiptForInvoice(invoice.getId(), recipient.providerId()))
                .legacy("Reçu de paiement AZENCE", "Votre paiement a été enregistré.")
                .build();
        transactionalMailPort.dispatch(command);
        return MailOutcome.SENT;
    }

    private boolean handleInvoiceFailed(Event event, Invoice invoice) {
        String paymentIntentId = StripeBillingModelAccess.firstPaymentIntentId(invoice);
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return false;
        }
        UUID providerId = providerIdFromInvoice(invoice);
        if (providerId == null) {
            return false;
        }
        return dispatchPaymentFailed(
                invoice.getCustomer(),
                invoice.getMetadata(),
                invoice.getAmountDue(),
                invoice.getCurrency(),
                "Votre paiement n'a pas abouti.",
                "",
                MailVariableFormatter.textOrEmpty(invoice.getHostedInvoiceUrl()),
                StripeEmailIdempotency.paymentFailedForPaymentIntent(paymentIntentId, providerId)
        );
    }

    private boolean handlePaymentIntentFailed(Event event, PaymentIntent intent) {
        if (intent.getMetadata() != null && intent.getMetadata().containsKey("chargeId")) {
            return false;
        }
        if (StripeBillingModelAccess.paymentIntentHandledByInvoice(intent)) {
            return false;
        }
        Recipient recipient = providerRecipient(intent.getCustomer(), intent.getMetadata());
        if (recipient == null) {
            return false;
        }
        return dispatchPaymentFailed(
                intent.getCustomer(),
                intent.getMetadata(),
                intent.getAmount(),
                intent.getCurrency(),
                "Votre paiement n'a pas abouti.",
                "",
                paymentsProperties.portalReturnUrl(),
                StripeEmailIdempotency.paymentFailedForPaymentIntent(intent.getId(), recipient.providerId())
        );
    }

    private MailOutcome handlePaymentIntentSucceeded(Event event, PaymentIntent intent) {
        Recipient recipient = providerRecipient(intent.getCustomer(), intent.getMetadata());
        if (!StripeCustomerReceiptPolicy.shouldSendCustomerReceipt(intent, recipient != null)) {
            return MailOutcome.NOT_APPLICABLE;
        }
        StripePaymentReceiptLinks.ReceiptLink receipt = StripePaymentReceiptLinks.resolve(intent, stripeClient);
        if (!receipt.available()) {
            return MailOutcome.NO_RECEIPT;
        }
        long amount = intent.getAmount() == null ? 0L : intent.getAmount();
        String currency = intent.getCurrency() == null ? "usd" : intent.getCurrency();
        MailLocale locale = sendLocale(TransactionalMailEvents.PAYMENT_RECEIPT);
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.PAYMENT_RECEIPT, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("description", "")
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .variable("date_paiement", MailVariableFormatter.formatDateOnly(Instant.now(), ZoneId.of("UTC"), locale))
                .variable("reference_paiement", MailVariableFormatter.textOrEmpty(intent.getId()))
                .variable("lien_recu", receipt.url())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(StripeEmailIdempotency.paymentReceiptForPaymentIntent(intent.getId(), recipient.providerId()))
                .legacy("Reçu de paiement AZENCE", "Votre paiement a été enregistré.")
                .build();
        transactionalMailPort.dispatch(command);
        return MailOutcome.SENT;
    }

    private UUID providerIdFromInvoice(Invoice invoice) {
        Recipient recipient = providerRecipient(invoice.getCustomer(), invoice.getMetadata());
        return recipient == null ? null : recipient.providerId();
    }

    private boolean dispatchPaymentFailed(
            String stripeCustomerId,
            Map<String, String> metadata,
            Long amountMinor,
            String currency,
            String reason,
            String retryAt,
            String link,
            String idempotencyKey
    ) {
        Recipient recipient = providerRecipient(stripeCustomerId, metadata);
        if (recipient == null || idempotencyKey == null) {
            return false;
        }
        long amount = amountMinor == null ? 0L : amountMinor;
        String cur = currency == null ? "usd" : currency;
        MailLocale locale = sendLocale(TransactionalMailEvents.PAYMENT_FAILED);
        String localizedReason = locale == MailLocale.EN
                ? "Your payment could not be completed."
                : reason;
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.PAYMENT_FAILED, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("description", "")
                .variable("montant", MailVariableFormatter.formatAmount(amount, cur, locale))
                .variable("devise", cur.toUpperCase())
                .variable("raison", localizedReason)
                .variable("date_nouvelle_tentative", MailVariableFormatter.textOrEmpty(retryAt))
                .variable("lien", MailVariableFormatter.textOrEmpty(link))
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(idempotencyKey)
                .legacy("Paiement échoué", localizedReason)
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handleInvoiceDue(Event event, Invoice invoice) {
        Recipient recipient = providerRecipient(invoice.getCustomer(), invoice.getMetadata());
        if (recipient == null || !StripeInvoicePayability.isPayableHostedInvoice(invoice)) {
            return false;
        }
        long amount = invoice.getAmountDue() == null ? 0L : invoice.getAmountDue();
        String currency = invoice.getCurrency() == null ? "usd" : invoice.getCurrency();
        MailLocale locale = sendLocale(TransactionalMailEvents.INVOICE_DUE);
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.INVOICE_DUE, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("numero_facture", MailVariableFormatter.textOrEmpty(invoice.getNumber()))
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .variable("date_echeance", formatDue(invoice, locale))
                .variable("lien_paiement", invoice.getHostedInvoiceUrl())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(StripeEmailIdempotency.invoiceDue(invoice.getId(), recipient.providerId()))
                .legacy("Facture disponible", "Une facture est disponible.")
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handleTrialWillEnd(Event event, StripeObject dataObject) {
        if (dataObject instanceof Subscription subscription) {
            Recipient recipient = providerRecipient(subscription.getCustomer(), subscription.getMetadata());
            if (recipient == null) {
                return false;
            }
            Long periodEnd = StripeBillingModelAccess.currentPeriodEnd(subscription);
            long anchor = subscription.getTrialEnd() != null
                    ? subscription.getTrialEnd()
                    : periodEnd == null ? 0L : periodEnd;
            if (anchor <= 0) {
                return false;
            }
            return handleSubscriptionRenewal(event, null, true, recipient, subscription.getId(), anchor);
        }
        return false;
    }

    private boolean handleSubscriptionRenewal(Event event, Invoice invoice, boolean trialEnd) {
        Recipient recipient = providerRecipient(
                invoice == null ? null : invoice.getCustomer(),
                invoice == null ? Map.of() : invoice.getMetadata());
        if (recipient == null) {
            return false;
        }
        long anchor = renewalAnchorSeconds(invoice);
        if (anchor <= 0) {
            return false;
        }
        String subscriptionId = StripeBillingModelAccess.subscriptionId(invoice);
        if (subscriptionId == null || subscriptionId.isBlank()) {
            subscriptionId = "unknown";
        }
        return handleSubscriptionRenewal(event, invoice, trialEnd, recipient, subscriptionId, anchor);
    }

    private boolean handleSubscriptionRenewal(
            Event event,
            Invoice invoice,
            boolean trialEnd,
            Recipient recipient,
            String subscriptionId,
            long anchorEpochSeconds
    ) {
        MailLocale locale = sendLocale(TransactionalMailEvents.SUBSCRIPTION_RENEWAL);
        String message = trialEnd
                ? (locale == MailLocale.EN ? "Your trial is ending soon." : "Votre essai se termine bientôt.")
                : (locale == MailLocale.EN ? "Your subscription will renew soon." : "Votre abonnement sera renouvelé.");
        long amount = invoice != null && invoice.getAmountDue() != null ? invoice.getAmountDue() : 0L;
        String currency = invoice != null && invoice.getCurrency() != null ? invoice.getCurrency() : "usd";
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.SUBSCRIPTION_RENEWAL, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("agence", recipient.agencyName())
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .variable("date_echeance", invoice == null ? "" : formatDue(invoice, locale))
                .variable("message_echeance", message)
                .variable("lien", paymentsProperties.portalReturnUrl())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(StripeEmailIdempotency.subscriptionNotice(subscriptionId, anchorEpochSeconds, recipient.providerId()))
                .legacy("Renouvellement d'abonnement", message)
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handleSubscriptionCanceled(Event event, Subscription subscription) {
        Recipient recipient = providerRecipient(subscription.getCustomer(), subscription.getMetadata());
        if (recipient == null) {
            return false;
        }
        MailLocale locale = sendLocale(TransactionalMailEvents.SUBSCRIPTION_CANCELED);
        String message = locale == MailLocale.EN
                ? "Your AZENCE subscription has ended."
                : "Votre abonnement AZENCE est terminé.";
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.SUBSCRIPTION_CANCELED, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("agence", recipient.agencyName())
                .variable("date_fin", StripeSubscriptionDates.formattedEnd(subscription, locale))
                .variable("message_fin", message)
                .variable("lien", paymentsProperties.portalReturnUrl())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey(StripeEmailIdempotency.subscriptionCanceled(subscription.getId(), recipient.providerId()))
                .legacy("Abonnement terminé", message)
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handleRefund(Event event, Charge charge) {
        Recipient recipient = providerRecipient(charge.getCustomer(), charge.getMetadata());
        if (recipient == null) {
            return false;
        }
        Refund refund = charge.getRefunds() == null || charge.getRefunds().getData().isEmpty()
                ? null
                : charge.getRefunds().getData().getFirst();
        long amount = refund != null && refund.getAmount() != null ? refund.getAmount() : 0L;
        String currency = charge.getCurrency() == null ? "usd" : charge.getCurrency();
        MailLocale locale = sendLocale(TransactionalMailEvents.REFUND_ISSUED);
        String delay = locale == MailLocale.EN
                ? "Your bank may take several business days to show the refund."
                : "Votre banque peut mettre quelques jours ouvrés à afficher le remboursement.";
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.REFUND_ISSUED, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("description", "")
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .variable("reference_remboursement", refund == null ? "" : MailVariableFormatter.textOrEmpty(refund.getId()))
                .variable("delai_banque", delay)
                .variable("lien", MailVariableFormatter.textOrEmpty(charge.getReceiptUrl()))
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", recipient.providerId().toString())
                .idempotencyKey("stripe:" + event.getId() + ":refund:" + recipient.providerId())
                .legacy("Remboursement émis", delay)
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handleConnectAction(Event event, Account account) {
        var requirements = account.getRequirements();
        if (requirements == null) {
            return false;
        }
        boolean due = (requirements.getCurrentlyDue() != null && !requirements.getCurrentlyDue().isEmpty())
                || (requirements.getPastDue() != null && !requirements.getPastDue().isEmpty());
        if (!due) {
            return false;
        }
        UUID providerId = providerIdFromMetadata(account.getMetadata());
        if (providerId == null) {
            providerId = connectAccountRepository.findByStripeAccountId(account.getId())
                    .map(row -> row.getProviderId())
                    .orElse(null);
        }
        if (providerId == null) {
            return false;
        }
        Recipient recipient = recipientForProvider(providerId);
        if (recipient == null) {
            return false;
        }
        String reqHash = hashRequirements(requirements.getCurrentlyDue(), requirements.getPastDue());
        MailLocale locale = sendLocale(TransactionalMailEvents.CONNECT_ACTION_REQUIRED);
        String link = connectService.onboardingUrlForProvider(providerId).orElse("");
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.CONNECT_ACTION_REQUIRED, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("agence", recipient.agencyName())
                .variable("message_action", locale == MailLocale.EN
                        ? "Stripe Connect requires updated information."
                        : "Stripe Connect demande une mise à jour de vos informations.")
                .variable("date_limite", "")
                .variable("lien", link)
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", providerId.toString())
                .idempotencyKey("stripe:" + event.getId() + ":connect_action:" + providerId + ":" + reqHash)
                .legacy("Action Connect requise", "Complétez votre compte Connect.")
                .build();
        transactionalMailPort.dispatch(command);
        return true;
    }

    private boolean handlePayout(Event event, Payout payout, boolean paid) {
        String connectAccountId = event.getAccount();
        if (connectAccountId == null || connectAccountId.isBlank()) {
            return false;
        }
        UUID providerId = connectAccountRepository.findByStripeAccountId(connectAccountId)
                .map(row -> row.getProviderId())
                .orElse(null);
        if (providerId == null) {
            return false;
        }
        Recipient recipient = recipientForProvider(providerId);
        if (recipient == null) {
            return false;
        }
        String mailEvent = paid ? TransactionalMailEvents.PAYOUT_SENT : TransactionalMailEvents.PAYOUT_FAILED;
        long amount = payout.getAmount() == null ? 0L : payout.getAmount();
        String currency = payout.getCurrency() == null ? "usd" : payout.getCurrency();
        MailLocale locale = sendLocale(mailEvent);
        TransactionalMailCommand.Builder builder = TransactionalMailCommand.builder(mailEvent, recipient.email())
                .locale(locale)
                .variable("prenom", recipient.prenom(locale))
                .variable("agence", recipient.agencyName())
                .variable("montant", MailVariableFormatter.formatAmount(amount, currency, locale))
                .variable("devise", currency.toUpperCase())
                .tag("stripe_event_type", event.getType())
                .tag("agency_id", providerId.toString())
                .idempotencyKey(StripeEmailIdempotency.payout(payout.getId(), providerId));
        if (paid) {
            Instant arrival = payout.getArrivalDate() == null
                    ? Instant.now()
                    : Instant.ofEpochSecond(payout.getArrivalDate());
            builder.variable("date_versement", MailVariableFormatter.formatInstant(arrival, ZoneId.of("UTC"), locale))
                    .variable("reference_versement", MailVariableFormatter.textOrEmpty(payout.getId()))
                    .variable("lien", "")
                    .legacy("Versement envoyé", "Un versement a été initié.");
        } else {
            builder.variable("raison", locale == MailLocale.EN
                    ? "The payout could not be completed."
                    : "Le versement n'a pas pu être effectué.")
                    .variable("lien", paymentsProperties.portalReturnUrl())
                    .legacy("Versement échoué", "Le versement a échoué.");
        }
        transactionalMailPort.dispatch(builder.build());
        return true;
    }

    private Recipient providerRecipient(String stripeCustomerId, Map<String, String> metadata) {
        UUID providerId = providerIdFromMetadata(metadata);
        if (providerId == null && stripeCustomerId != null) {
            providerId = customerRepository.findByStripeCustomerId(stripeCustomerId)
                    .map(Customer::getProviderId)
                    .orElse(null);
        }
        if (providerId == null) {
            return null;
        }
        return recipientForProvider(providerId);
    }

    private Recipient recipientForProvider(UUID providerId) {
        return userRepository.findById(providerId).map(user -> new Recipient(
                providerId,
                user.getEmail(),
                user.getDisplayName(),
                MailVariableFormatter.textOrEmpty(user.getDisplayName())
        )).orElse(null);
    }

    private MailLocale sendLocale(String event) {
        return transactionalMailPort.resolveSendLocale(event, MailLocaleResolver.recipientDefault());
    }

    private static UUID providerIdFromMetadata(Map<String, String> metadata) {
        if (metadata == null || !metadata.containsKey("providerId")) {
            return null;
        }
        try {
            return UUID.fromString(metadata.get("providerId"));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static long renewalAnchorSeconds(Invoice invoice) {
        if (invoice.getPeriodEnd() != null) {
            return invoice.getPeriodEnd();
        }
        if (invoice.getLines() != null
                && invoice.getLines().getData() != null
                && !invoice.getLines().getData().isEmpty()
                && invoice.getLines().getData().getFirst().getPeriod() != null
                && invoice.getLines().getData().getFirst().getPeriod().getEnd() != null) {
            return invoice.getLines().getData().getFirst().getPeriod().getEnd();
        }
        return 0L;
    }

    private static String formatDue(Invoice invoice, MailLocale locale) {
        if (invoice.getDueDate() == null) {
            return "";
        }
        return MailVariableFormatter.formatInstant(Instant.ofEpochSecond(invoice.getDueDate()), ZoneId.of("UTC"), locale);
    }

    private static String hashRequirements(java.util.List<String> currentlyDue, java.util.List<String> pastDue) {
        String raw = String.valueOf(currentlyDue) + "|" + pastDue;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        } catch (Exception ex) {
            return "req";
        }
    }

    private boolean stripeMailUrlsAllowed() {
        return stripeMailRuntime.allowsCustomerFacingUrl(paymentsProperties.portalReturnUrl(), "PAYMENTS_PORTAL_RETURN_URL");
    }

    private enum MailOutcome {
        SENT,
        NOT_APPLICABLE,
        NO_RECEIPT
    }

    private record Recipient(UUID providerId, String email, String displayName, String agencyName) {
        String prenom(MailLocale locale) {
            return MailVariableFormatter.greetingName(displayName, locale);
        }
    }
}
