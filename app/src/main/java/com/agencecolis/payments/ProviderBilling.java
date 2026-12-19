package com.agencecolis.payments;

import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.Subscription;
import com.agencecolis.payments.domain.SubscriptionGrant;
import com.agencecolis.payments.domain.SubscriptionPlan;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.SubscriptionGrantRepository;
import com.agencecolis.payments.repo.SubscriptionPlanRepository;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.payments.service.StripePaymentCardService;
import com.agencecolis.payments.service.StripeSubscriptionAdminService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ProviderBilling {

    private final CustomerRepository customerRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionGrantRepository grantRepository;
    private final SubscriptionPlanRepository planRepository;
    private final ConnectAccountRepository connectAccountRepository;
    private final StripeSubscriptionAdminService stripeSubscriptionAdminService;

    @Transactional(readOnly = true)
    public Map<UUID, State> states(Collection<UUID> providerUserIds) {
        if (providerUserIds == null || providerUserIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> amounts = new HashMap<>();
        for (SubscriptionPlan plan : planRepository.findAll()) {
            amounts.put(plan.getCode().toUpperCase(Locale.ROOT), plan.getAmountCents());
        }
        Map<UUID, Customer> customers = new HashMap<>();
        for (Customer customer : customerRepository.findByProviderIdIn(providerUserIds)) {
            customers.put(customer.getProviderId(), customer);
        }
        Map<UUID, Subscription> subscriptions = latestSubscriptions(customers);
        Map<UUID, List<SubscriptionGrant>> grants = new HashMap<>();
        for (SubscriptionGrant grant : grantRepository.findByProviderIdIn(providerUserIds)) {
            grants.computeIfAbsent(grant.getProviderId(), key -> new ArrayList<>()).add(grant);
        }
        Map<UUID, String> connect = new HashMap<>();
        for (ConnectAccount account : connectAccountRepository.findByProviderIdIn(providerUserIds)) {
            connect.put(account.getProviderId(), account.getStatus());
        }

        Map<UUID, State> states = new HashMap<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (UUID providerId : providerUserIds) {
            List<Period> history = new ArrayList<>();
            Subscription subscription = subscriptions.get(providerId);
            boolean hasBillingCustomer = customers.containsKey(providerId);
            if (subscription != null) {
                history.add(stripePeriod(subscription, amounts, hasBillingCustomer));
            }
            for (SubscriptionGrant grant : grants.getOrDefault(providerId, List.of())) {
                history.add(grantPeriod(grant, today));
            }
            history.sort(Comparator.comparing(Period::startedOn).reversed());
            boolean grantActive = grants.getOrDefault(providerId, List.of()).stream()
                    .anyMatch(grant -> covers(grant, today));
            boolean stripeActive = subscription != null
                    && !subscription.isRefunded()
                    && isLiveSubscriptionStatus(subscription.getStatus());
            String subscriptionStatus = grantActive || stripeActive
                    ? "active"
                    : subscriptionStatus(subscription == null ? null : subscription.getStatus());
            states.put(providerId, new State(
                    subscriptionStatus,
                    connectStatus(connect.get(providerId), connect.containsKey(providerId)),
                    history
            ));
        }
        return states;
    }

    @Transactional
    public void grant(UUID providerUserId, String plan, LocalDate startedOn, LocalDate endedOn) {
        String code = planCode(plan);
        if (startedOn == null || endedOn == null || endedOn.isBefore(startedOn)) {
            throw new BadRequestException("End date must be on or after the start date.");
        }
        SubscriptionPlan catalog = planRepository.findById(code)
                .orElseThrow(() -> new BadRequestException("Unknown plan: " + plan));
        saveGrant(providerUserId, code, catalog.getAmountCents(), startedOn, endedOn);
    }

    @Transactional
    public void grantFor(UUID providerUserId, String plan, int units) {
        String code = planCode(plan);
        int max = "YEARLY".equals(code) ? 5 : 12;
        if (units < 1 || units > max) {
            throw new BadRequestException("Subscription length is out of range.");
        }
        SubscriptionPlan catalog = planRepository.findById(code)
                .orElseThrow(() -> new BadRequestException("Unknown plan: " + plan));
        LocalDate startedOn = LocalDate.now(ZoneOffset.UTC);
        LocalDate endedOn = "YEARLY".equals(code) ? startedOn.plusYears(units) : startedOn.plusMonths(units);
        saveGrant(providerUserId, code, catalog.getAmountCents() * units, startedOn, endedOn);
    }

    private void saveGrant(UUID providerUserId, String code, long amountCents, LocalDate startedOn, LocalDate endedOn) {
        grantRepository.save(new SubscriptionGrant(
                UUID.randomUUID(),
                providerUserId,
                code,
                amountCents,
                startedOn,
                endedOn,
                Instant.now()
        ));
    }

    @Transactional
    public void refundStripeSubscription(UUID providerUserId, UUID subscriptionId) {
        if (subscriptionId == null) {
            throw new BadRequestException("Choose one Stripe subscription period.");
        }
        if (grantRepository.findByProviderIdAndIdIn(providerUserId, List.of(subscriptionId)).size() == 1) {
            throw new BadRequestException(
                    "This period was not paid through Stripe. Cancel the admin grant instead.");
        }
        Customer customer = customerRepository.findByProviderId(providerUserId)
                .orElseThrow(() -> new BadRequestException("This provider has no Stripe billing customer."));
        Subscription subscription = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new NotFoundException("Subscription period not found."));
        if (!subscription.getCustomerId().equals(customer.getId())) {
            throw new NotFoundException("Subscription period not found.");
        }
        SubscriptionWindow window = subscriptionWindow(subscription);
        stripeSubscriptionAdminService.refundAndCancel(customer, subscription, window.startedOn(), window.endedOn());
    }

    @Transactional(readOnly = true)
    public Optional<StripePaymentCardService.Card> subscriptionPaymentCard(UUID providerUserId, UUID subscriptionId) {
        if (subscriptionId == null) {
            return Optional.empty();
        }
        if (grantRepository.findByProviderIdAndIdIn(providerUserId, List.of(subscriptionId)).size() == 1) {
            return Optional.empty();
        }
        Customer customer = customerRepository.findByProviderId(providerUserId).orElse(null);
        if (customer == null) {
            return Optional.empty();
        }
        Subscription subscription = subscriptionRepository.findById(subscriptionId).orElse(null);
        if (subscription == null || !subscription.getCustomerId().equals(customer.getId())) {
            return Optional.empty();
        }
        SubscriptionWindow window = subscriptionWindow(subscription);
        return stripeSubscriptionAdminService.paymentCardForPeriod(customer, window.startedOn(), window.endedOn());
    }

    @Transactional
    public void cancelGrants(UUID providerUserId, Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BadRequestException("Choose at least one period.");
        }
        List<UUID> distinct = ids.stream().distinct().toList();
        List<SubscriptionGrant> grantRows = grantRepository.findByProviderIdAndIdIn(providerUserId, distinct);
        if (grantRows.size() != distinct.size()) {
            throw new BadRequestException("Only admin-granted periods can be cancelled here.");
        }
        grantRows.forEach(SubscriptionGrant::markRefunded);
    }

    private SubscriptionWindow subscriptionWindow(Subscription subscription) {
        String plan = uiPlan(subscription.getPlan());
        LocalDate end = subscription.getRenewalAt() == null
                ? LocalDate.now(ZoneOffset.UTC)
                : subscription.getRenewalAt().atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate start = "yearly".equals(plan) ? end.minusYears(1) : end.minusMonths(1);
        return new SubscriptionWindow(start, end);
    }

    private record SubscriptionWindow(LocalDate startedOn, LocalDate endedOn) {
    }

    private Map<UUID, Subscription> latestSubscriptions(Map<UUID, Customer> customers) {
        if (customers.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> customerToProvider = new HashMap<>();
        for (Customer customer : customers.values()) {
            customerToProvider.put(customer.getId(), customer.getProviderId());
        }
        Map<UUID, Subscription> latest = new HashMap<>();
        for (Subscription subscription : subscriptionRepository.findByCustomerIdIn(customerToProvider.keySet())) {
            UUID providerId = customerToProvider.get(subscription.getCustomerId());
            Subscription current = latest.get(providerId);
            if (current == null || newer(subscription, current)) {
                latest.put(providerId, subscription);
            }
        }
        return latest;
    }

    private static boolean newer(Subscription candidate, Subscription current) {
        if (candidate.getRenewalAt() == null) {
            return false;
        }
        if (current.getRenewalAt() == null) {
            return true;
        }
        return candidate.getRenewalAt().isAfter(current.getRenewalAt());
    }

    private static Period stripePeriod(Subscription subscription, Map<String, Long> amounts, boolean hasBillingCustomer) {
        String plan = uiPlan(subscription.getPlan());
        LocalDate end = subscription.getRenewalAt() == null
                ? null
                : subscription.getRenewalAt().atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate start = end == null
                ? LocalDate.now(ZoneOffset.UTC)
                : "yearly".equals(plan) ? end.minusYears(1) : end.minusMonths(1);
        String status = subscriptionStatus(subscription.getStatus());
        boolean live = "active".equals(status) || "past_due".equals(status);
        String code = subscription.getPlan() == null ? "MONTHLY" : subscription.getPlan().toUpperCase(Locale.ROOT);
        boolean refunded = subscription.isRefunded();
        boolean paidThroughStripe = hasBillingCustomer && !refunded;
        return new Period(
                subscription.getId(),
                start,
                live && !refunded ? null : end,
                refunded ? "inactive" : status,
                plan,
                amounts.getOrDefault(code, 0L),
                refunded,
                "stripe",
                paidThroughStripe
        );
    }

    private static Period grantPeriod(SubscriptionGrant grant, LocalDate today) {
        String status = grant.isRefunded()
                ? "inactive"
                : covers(grant, today) ? "active" : "inactive";
        return new Period(
                grant.getId(),
                grant.getStartedOn(),
                grant.getEndedOn(),
                status,
                uiPlan(grant.getPlan()),
                grant.getAmountCents(),
                grant.isRefunded(),
                "grant",
                false
        );
    }

    private static boolean covers(SubscriptionGrant grant, LocalDate today) {
        return !grant.isRefunded()
                && !grant.getStartedOn().isAfter(today)
                && !grant.getEndedOn().isBefore(today);
    }

    private static String planCode(String plan) {
        if (plan == null) {
            throw new BadRequestException("Unknown plan.");
        }
        String normalized = plan.trim().toLowerCase(Locale.ROOT);
        if ("monthly".equals(normalized) || "month".equals(normalized)) {
            return "MONTHLY";
        }
        if ("yearly".equals(normalized) || "year".equals(normalized)) {
            return "YEARLY";
        }
        throw new BadRequestException("Unknown plan: " + plan);
    }

    private static String uiPlan(String plan) {
        if (plan != null && plan.toUpperCase(Locale.ROOT).startsWith("YEAR")) {
            return "yearly";
        }
        return "monthly";
    }

    private static boolean isLiveSubscriptionStatus(String raw) {
        if (raw == null) {
            return false;
        }
        String status = raw.trim().toLowerCase(Locale.ROOT);
        return "active".equals(status) || "trialing".equals(status) || "past_due".equals(status);
    }

    private static String subscriptionStatus(String raw) {
        if (raw == null) {
            return "inactive";
        }
        String status = raw.trim().toLowerCase(Locale.ROOT);
        if ("active".equals(status) || "trialing".equals(status)) {
            return "active";
        }
        if ("past_due".equals(status) || "unpaid".equals(status)) {
            return "past_due";
        }
        return "inactive";
    }

    private static String connectStatus(String raw, boolean present) {
        if (!present || raw == null || raw.isBlank()) {
            return "none";
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "active" -> "ready";
            case "restricted" -> "action";
            case "pending" -> "pending";
            default -> "pending";
        };
    }

    public record Period(
            UUID id,
            LocalDate startedOn,
            LocalDate endedOn,
            String status,
            String plan,
            long amountCents,
            boolean refunded,
            String source,
            boolean paidThroughStripe
    ) {
    }

    public record State(String subscriptionStatus, String connectStatus, List<Period> history) {
    }
}
