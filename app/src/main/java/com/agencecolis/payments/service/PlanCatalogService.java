package com.agencecolis.payments.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.identity.service.MoneyStepUpService;
import com.agencecolis.payments.domain.SubscriptionPlan;
import com.agencecolis.payments.repo.SubscriptionPlanRepository;
import com.agencecolis.payments.web.dto.PlanResponse;
import com.agencecolis.payments.web.dto.UpdatePlansRequest;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.security.JwtPrincipal;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Price;
import com.stripe.param.PriceCreateParams;
import com.stripe.param.PriceListParams;
import com.stripe.param.PriceUpdateParams;
import com.stripe.param.ProductCreateParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PlanCatalogService {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final StripeClient stripeClient;
    private final MoneyStepUpService moneyStepUpService;
    private final AdminAccess adminAccess;
    @Transactional(readOnly = true)
    public List<PlanResponse> list() {
        return subscriptionPlanRepository.findAllByOrderByCodeAsc().stream()
                .map(PlanCatalogService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionPlan requireEnabled(String planCode) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(normalize(planCode))
                .orElseThrow(() -> new BadRequestException("Unknown plan: " + planCode));
        if (!plan.isEnabled()) {
            throw new BadRequestException("Plan is not available.");
        }
        return plan;
    }

    @Transactional
    public List<PlanResponse> update(JwtPrincipal principal, UpdatePlansRequest request) {
        adminAccess.require(principal, AdminPermission.SETTINGS_UPDATE);
        moneyStepUpService.require(principal);
        Set<String> seen = new HashSet<>();
        for (UpdatePlansRequest.PlanChange change : request.plans()) {
            String code = normalize(change.code());
            if (!seen.add(code)) {
                throw new BadRequestException("Duplicate plan: " + code);
            }
            SubscriptionPlan plan = subscriptionPlanRepository.findById(code)
                    .orElseThrow(() -> new BadRequestException("Unknown plan: " + code));
            syncStripePrice(plan, change.amountCents());
            plan.apply(change.amountCents(), change.enabled(), plan.getStripeProductId(), plan.getStripePriceId());
            subscriptionPlanRepository.save(plan);
        }
        return list();
    }

    private void syncStripePrice(SubscriptionPlan plan, long amountCents) {
        boolean amountChanged = plan.getAmountCents() != amountCents;
        boolean missingPrice = plan.getStripePriceId() == null || plan.getStripePriceId().isBlank();
        if (!amountChanged && !missingPrice && plan.getStripeProductId() != null && !plan.getStripeProductId().isBlank()) {
            return;
        }
        try {
            String productId = ensureProduct(plan);
            String previousPriceId = plan.getStripePriceId();
            String priceId = previousPriceId;
            if (amountChanged || missingPrice) {
                priceId = reuseOrCreatePrice(plan, productId, amountCents);
                if (previousPriceId != null && !previousPriceId.isBlank() && !previousPriceId.equals(priceId)) {
                    stripeClient.prices().update(previousPriceId, PriceUpdateParams.builder().setActive(false).build());
                }
            }
            plan.apply(plan.getAmountCents(), plan.isEnabled(), productId, priceId);
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to create Stripe price: " + ex.getMessage());
        }
    }

    private String ensureProduct(SubscriptionPlan plan) throws StripeException {
        if (plan.getStripeProductId() != null && !plan.getStripeProductId().isBlank()) {
            return plan.getStripeProductId();
        }
        var product = stripeClient.products().create(ProductCreateParams.builder()
                .setName("Agence Colis " + plan.getName())
                .putMetadata("plan", plan.getCode())
                .build());
        return product.getId();
    }

    private String reuseOrCreatePrice(SubscriptionPlan plan, String productId, long amountCents) throws StripeException {
        String interval = plan.getInterval().trim().toLowerCase(Locale.ROOT);
        String currency = plan.getCurrency().trim().toLowerCase(Locale.ROOT);
        var listed = stripeClient.prices().list(PriceListParams.builder()
                .setProduct(productId)
                .setCurrency(currency)
                .setLimit(100L)
                .build());
        for (Price price : listed.getData()) {
            if (price.getUnitAmount() == null || price.getUnitAmount() != amountCents) continue;
            if (price.getRecurring() == null || price.getRecurring().getInterval() == null) continue;
            if (!interval.equals(price.getRecurring().getInterval().trim().toLowerCase(Locale.ROOT))) continue;
            if (!Boolean.TRUE.equals(price.getActive())) {
                stripeClient.prices().update(price.getId(), PriceUpdateParams.builder().setActive(true).build());
            }
            return price.getId();
        }
        return createPrice(plan, productId, amountCents);
    }

    private String createPrice(SubscriptionPlan plan, String productId, long amountCents) throws StripeException {
        PriceCreateParams.Recurring.Interval interval = PriceCreateParams.Recurring.Interval.valueOf(
                plan.getInterval().trim().toUpperCase(Locale.ROOT)
        );
        var price = stripeClient.prices().create(PriceCreateParams.builder()
                .setProduct(productId)
                .setCurrency(plan.getCurrency().toLowerCase(Locale.ROOT))
                .setUnitAmount(amountCents)
                .setRecurring(PriceCreateParams.Recurring.builder().setInterval(interval).build())
                .putMetadata("plan", plan.getCode())
                .build());
        return price.getId();
    }

    private static String normalize(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Plan is required.");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private static PlanResponse toResponse(SubscriptionPlan plan) {
        return new PlanResponse(
                plan.getCode(),
                plan.getName(),
                plan.getAmountCents(),
                plan.getCurrency(),
                plan.getInterval(),
                plan.isEnabled()
        );
    }
}
