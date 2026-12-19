package com.agencecolis.payments.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.PromoCode;
import com.agencecolis.payments.domain.ProviderPromo;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.PromoCodeRepository;
import com.agencecolis.payments.repo.ProviderPromoRepository;
import com.agencecolis.payments.web.dto.PromoResponse;
import com.agencecolis.payments.web.dto.PromoWriteRequest;
import com.agencecolis.payments.web.dto.RedeemPromoResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.param.CouponCreateParams;
import com.stripe.param.PromotionCodeCreateParams;
import com.stripe.param.PromotionCodeUpdateParams;
import com.stripe.param.SubscriptionListParams;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PromoService {

    private final StripeClient stripeClient;
    private final PaymentsProperties paymentsProperties;
    private final PromoCodeRepository promoCodeRepository;
    private final ProviderPromoRepository providerPromoRepository;
    private final ConnectAccountRepository connectAccountRepository;
    private final CustomerRepository customerRepository;
    private final AdminAccess adminAccess;

    @Transactional
    public List<PromoResponse> list(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.PROMOS_READ);
        return promoCodeRepository.findAllByOrderByCodeAsc().stream()
                .peek(this::relaxFirstTimeRestriction)
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public PromoResponse create(JwtPrincipal principal, PromoWriteRequest request) {
        adminAccess.require(principal, AdminPermission.PROMOS_CREATE);
        String code = normalizeCode(request.code());
        if (promoCodeRepository.findByCodeIgnoreCase(code).isPresent()) {
            throw new ConflictException("Promo code already exists.");
        }
        ValidatedPromo fields = validate(request, code);
        StripePromo stripe = createStripePromo(fields);
        PromoCode saved = promoCodeRepository.save(new PromoCode(
                UUID.randomUUID(),
                fields.code(),
                fields.kind(),
                fields.value(),
                fields.limitType(),
                fields.planInterval(),
                fields.maxUses(),
                fields.expiresAt(),
                fields.email(),
                stripe.couponId(),
                stripe.promotionCodeId()
        ));
        return toResponse(saved);
    }

    @Transactional
    public PromoResponse update(JwtPrincipal principal, String currentCode, PromoWriteRequest request) {
        adminAccess.require(principal, AdminPermission.PROMOS_UPDATE);
        PromoCode promo = requirePromo(currentCode);
        ValidatedPromo fields = validate(request, normalizeCode(request.code()));
        if (promoCodeRepository.existsByCodeIgnoreCaseAndIdNot(fields.code(), promo.getId())) {
            throw new ConflictException("Promo code already exists.");
        }
        boolean discountChanged = !promo.getKind().equals(fields.kind())
                || promo.getValue().compareTo(fields.value()) != 0;
        if (discountChanged || !promo.getCode().equals(fields.code())) {
            archiveStripe(promo.getStripePromotionCodeId());
            StripePromo stripe = createStripePromo(fields);
            promo.replaceStripeIds(stripe.couponId(), stripe.promotionCodeId());
            promo.rename(fields.code());
        }
        promo.applyLimits(fields.maxUses(), fields.expiresAt(), fields.email(), fields.planInterval());
        syncStripeLimits(promo);
        return toResponse(promo);
    }

    @Transactional
    public PromoResponse setActive(JwtPrincipal principal, String code, boolean active) {
        adminAccess.require(principal, AdminPermission.PROMOS_UPDATE);
        PromoCode promo = requirePromo(code);
        try {
            stripeClient.promotionCodes().update(
                    promo.getStripePromotionCodeId(),
                    PromotionCodeUpdateParams.builder().setActive(active).build()
            );
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to update Stripe promotion code: " + ex.getMessage());
        }
        promo.setActive(active);
        return toResponse(promo);
    }

    @Transactional
    public void delete(JwtPrincipal principal, String code) {
        adminAccess.require(principal, AdminPermission.PROMOS_DELETE);
        PromoCode promo = requirePromo(code);
        archiveStripe(promo.getStripePromotionCodeId());
        if (providerPromoRepository.existsByPromoId(promo.getId())) {
            promo.setActive(false);
            return;
        }
        promoCodeRepository.delete(promo);
    }

    @Transactional
    public RedeemPromoResponse redeem(JwtPrincipal principal, String rawCode) {
        requireProvider(principal);
        Optional<ProviderPromo> existingClaim = providerPromoRepository.findByProviderId(principal.id());
        if (existingClaim.isPresent()) {
            ProviderPromo claim = existingClaim.get();
            if (claim.isSubscriptionApplied()) {
                throw new ConflictException("This promo code has already been used.");
            }
            throw new ConflictException("A promo code was already applied to this provider.");
        }
        PromoCode promo = requireActivePromo(rawCode);
        relaxFirstTimeRestriction(promo);
        if (promo.getEmail() != null && !promo.getEmail().isBlank()
                && !promo.getEmail().equalsIgnoreCase(principal.email())) {
            throw new ForbiddenException("This promo code is reserved for another account.");
        }
        if ("once".equals(promo.getLimitType()) && promo.getUsedCount() >= 1) {
            throw new BadRequestException("This promo code has already been used.");
        }
        if ("count".equals(promo.getLimitType())
                && promo.getMaxUses() != null
                && promo.getUsedCount() >= promo.getMaxUses()) {
            throw new BadRequestException("This promo code has reached its redemption limit.");
        }
        if ("period".equals(promo.getLimitType())
                && promo.getExpiresAt() != null
                && promo.getExpiresAt().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new BadRequestException("This promo code has expired.");
        }
        ProviderPromo claim = providerPromoRepository.save(new ProviderPromo(
                UUID.randomUUID(),
                principal.id(),
                promo.getId()
        ));
        promo.incrementUsed();
        if (connectIsActive(principal.id())) {
            claim.grant();
        }
        return toRedeemResponse(promo, claim);
    }

    @Transactional
    public RedeemPromoResponse redeemIfNeeded(JwtPrincipal principal, String rawCode) {
        return providerPromoRepository.findByProviderId(principal.id())
                .map(claim -> {
                    PromoCode existing = promoCodeRepository.findById(claim.getPromoId())
                            .orElseThrow(() -> new NotFoundException("Promo code not found."));
                    if (!existing.getCode().equalsIgnoreCase(normalizeCode(rawCode))) {
                        throw new ConflictException("A promo code was already applied to this provider.");
                    }
                    return toRedeemResponse(existing, claim);
                })
                .orElseGet(() -> redeem(principal, rawCode));
    }

    @Transactional
    public void release(JwtPrincipal principal) {
        requireProvider(principal);
        providerPromoRepository.findByProviderId(principal.id()).ifPresent(claim -> {
            if (hasLiveStripeSubscription(principal.id())) {
                throw new ConflictException("This promo code can no longer be removed.");
            }
            if (!claim.isFeeWaived() || "consumed".equals(claim.getStatus())) {
                throw new ConflictException("This promo code can no longer be removed.");
            }
            promoCodeRepository.findById(claim.getPromoId()).ifPresent(PromoCode::decrementUsed);
            providerPromoRepository.delete(claim);
        });
    }

    @Transactional
    public void grantOnFirstConnect(UUID providerId) {
        providerPromoRepository.findByProviderId(providerId).ifPresent(claim -> {
            if ("pending".equals(claim.getStatus())) {
                claim.grant();
            }
        });
    }

    @Transactional
    public void markSubscriptionApplied(UUID providerId) {
        providerPromoRepository.findByProviderId(providerId).ifPresent(ProviderPromo::markSubscriptionApplied);
    }

    @Transactional(readOnly = true)
    public Optional<RedeemPromoResponse> current(JwtPrincipal principal) {
        requireProvider(principal);
        return providerPromoRepository.findByProviderId(principal.id())
                .flatMap(claim -> promoCodeRepository.findById(claim.getPromoId())
                        .map(promo -> toRedeemResponse(promo, claim)));
    }

    @Transactional
    public Optional<PromoCode> consumeSubscriptionDiscount(UUID providerId, String planCode, String billingInterval) {
        ProviderPromo claim = providerPromoRepository.findByProviderIdForUpdate(providerId).orElse(null);
        if (claim == null) {
            return Optional.empty();
        }
        if (hasLiveStripeSubscription(providerId)) {
            claim.markSubscriptionApplied();
            return Optional.empty();
        }
        PromoCode promo = promoCodeRepository.findById(claim.getPromoId()).orElse(null);
        if (promo == null || !promo.isActive() || !matchesPlan(promo, planCode, billingInterval)) {
            return Optional.empty();
        }
        claim.markSubscriptionApplied();
        return Optional.of(promo);
    }

    @Transactional(readOnly = true)
    public Optional<PromoCode> checkoutPromo(UUID providerId) {
        return checkoutPromo(providerId, null, null);
    }

    @Transactional(readOnly = true)
    public Optional<PromoCode> checkoutPromo(UUID providerId, String planCode, String billingInterval) {
        return providerPromoRepository.findByProviderId(providerId)
                .filter(claim -> "pending".equals(claim.getStatus()) || "granted".equals(claim.getStatus()))
                .filter(claim -> !claim.isSubscriptionApplied())
                .flatMap(claim -> promoCodeRepository.findById(claim.getPromoId()))
                .filter(PromoCode::isActive)
                .filter(promo -> planCode == null && billingInterval == null
                        || matchesPlan(promo, planCode, billingInterval));
    }

    @Transactional(readOnly = true)
    public long discountedUnitAmount(UUID providerId, long amountCents, String planCode, String billingInterval) {
        return checkoutPromo(providerId, planCode, billingInterval)
                .map(promo -> applyDiscount(amountCents, promo))
                .orElse(amountCents);
    }

    @Transactional(readOnly = true)
    public void applyToCheckout(
            SessionCreateParams.Builder builder,
            UUID providerId,
            String planCode,
            String billingInterval,
            boolean amountAlreadyDiscounted
    ) {
        if (amountAlreadyDiscounted) {
            return;
        }
        Optional<String> couponId = checkoutPromo(providerId, planCode, billingInterval)
                .map(PromoCode::getStripeCouponId);
        if (couponId.isPresent()) {
            builder.addDiscount(SessionCreateParams.Discount.builder()
                    .setCoupon(couponId.get())
                    .build());
        }
    }

    static long applyDiscount(long amountCents, PromoCode promo) {
        if ("percent".equalsIgnoreCase(promo.getKind())) {
            BigDecimal factor = BigDecimal.ONE.subtract(
                    promo.getValue().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
            return Math.max(0L, factor.multiply(BigDecimal.valueOf(amountCents))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValue());
        }
        long off = promo.getValue().movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
        return Math.max(0L, amountCents - off);
    }

    @Transactional(readOnly = true)
    public boolean shouldWaivePlatformFee(UUID providerId) {
        return providerPromoRepository.findByProviderId(providerId)
                .filter(claim -> "granted".equals(claim.getStatus()) || "pending".equals(claim.getStatus()))
                .map(ProviderPromo::isFeeWaived)
                .orElse(false);
    }

    @Transactional
    public void consumeFeeWaiver(UUID providerId) {
        providerPromoRepository.findByProviderId(providerId).ifPresent(claim -> {
            if (claim.isFeeWaived()) {
                claim.consumeFeeWaiver();
            }
        });
    }

    private PromoCode requirePromo(String code) {
        return promoCodeRepository.findByCodeIgnoreCase(normalizeCode(code))
                .orElseThrow(() -> new NotFoundException("Promo code not found."));
    }

    private PromoCode requireActivePromo(String code) {
        PromoCode promo = requirePromo(code);
        if (!promo.isActive()) {
            throw new BadRequestException("This promo code is inactive.");
        }
        return promo;
    }

    private boolean hasLiveStripeSubscription(UUID providerId) {
        String stripeCustomerId = customerRepository.findByProviderId(providerId)
                .map(Customer::getStripeCustomerId)
                .orElse(null);
        if (stripeCustomerId == null) {
            return false;
        }
        try {
            var subscriptions = stripeClient.subscriptions().list(SubscriptionListParams.builder()
                    .setCustomer(stripeCustomerId)
                    .setStatus(SubscriptionListParams.Status.ALL)
                    .setLimit(10L)
                    .build());
            return subscriptions.getData().stream().anyMatch(subscription -> {
                String status = subscription.getStatus() == null
                        ? ""
                        : subscription.getStatus().trim().toLowerCase(Locale.ROOT);
                return "active".equals(status) || "trialing".equals(status) || "past_due".equals(status);
            });
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to verify subscription: " + ex.getMessage());
        }
    }

    private boolean connectIsActive(UUID providerId) {
        return connectAccountRepository.findByProviderId(providerId)
                .map(ConnectAccount::getStatus)
                .filter("active"::equalsIgnoreCase)
                .isPresent();
    }

    private ValidatedPromo validate(PromoWriteRequest request, String code) {
        String kind = request.kind().trim().toLowerCase(Locale.ROOT);
        String limit = request.limit().trim().toLowerCase(Locale.ROOT);
        BigDecimal value = request.value().setScale(2, RoundingMode.HALF_UP);
        if ("percent".equals(kind) && value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BadRequestException("Percent discount must be at most 100.");
        }
        Integer maxUses = request.maxUses();
        LocalDate expiresAt = request.expiresAt();
        if ("once".equals(limit)) {
            maxUses = 1;
        } else if ("count".equals(limit)) {
            if (maxUses == null || maxUses < 1) {
                throw new BadRequestException("A positive maxUses is required.");
            }
        } else if ("period".equals(limit)) {
            if (expiresAt == null) {
                throw new BadRequestException("expiresAt is required for a period limit.");
            }
        } else {
            throw new BadRequestException("Unknown promo limit.");
        }
        String email = request.email() == null || request.email().isBlank()
                ? null
                : request.email().trim().toLowerCase(Locale.ROOT);
        String planInterval = request.planInterval().trim().toLowerCase(Locale.ROOT);
        if (!"month".equals(planInterval) && !"year".equals(planInterval)) {
            throw new BadRequestException("planInterval must be month or year.");
        }
        return new ValidatedPromo(code, kind, value, limit, planInterval, maxUses, expiresAt, email);
    }

    private StripePromo createStripePromo(ValidatedPromo fields) {
        try {
            CouponCreateParams.Builder coupon = CouponCreateParams.builder()
                    .setDuration(CouponCreateParams.Duration.ONCE)
                    .setName("AZENCE " + fields.code());
            if ("percent".equals(fields.kind())) {
                coupon.setPercentOff(fields.value());
            } else {
                coupon.setAmountOff(fields.value().movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact())
                        .setCurrency(paymentsProperties.defaultCurrency().toLowerCase(Locale.ROOT));
            }
            var createdCoupon = stripeClient.coupons().create(coupon.build());
            PromotionCodeCreateParams.Builder promo = PromotionCodeCreateParams.builder()
                    .setPromotion(PromotionCodeCreateParams.Promotion.builder()
                            .setType(PromotionCodeCreateParams.Promotion.Type.COUPON)
                            .setCoupon(createdCoupon.getId())
                            .build())
                    .setCode(fields.code());
            if (fields.maxUses() != null) {
                promo.setMaxRedemptions((long) fields.maxUses());
            }
            if (fields.expiresAt() != null) {
                promo.setExpiresAt(fields.expiresAt().atTime(LocalTime.MAX).toEpochSecond(ZoneOffset.UTC));
            }
            var createdPromo = stripeClient.promotionCodes().create(promo.build());
            return new StripePromo(createdCoupon.getId(), createdPromo.getId());
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to create Stripe promo: " + ex.getMessage());
        }
    }

    private void syncStripeLimits(PromoCode promo) {
        try {
            stripeClient.promotionCodes().update(
                    promo.getStripePromotionCodeId(),
                    PromotionCodeUpdateParams.builder().setActive(promo.isActive()).build()
            );
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to update Stripe promotion code: " + ex.getMessage());
        }
    }

    private void relaxFirstTimeRestriction(PromoCode promo) {
        try {
            var stripePromo = stripeClient.promotionCodes().retrieve(promo.getStripePromotionCodeId());
            if (stripePromo.getRestrictions() == null
                    || !Boolean.TRUE.equals(stripePromo.getRestrictions().getFirstTimeTransaction())) {
                return;
            }
            archiveStripe(promo.getStripePromotionCodeId());
            PromotionCodeCreateParams.Builder replacement = PromotionCodeCreateParams.builder()
                    .setPromotion(PromotionCodeCreateParams.Promotion.builder()
                            .setType(PromotionCodeCreateParams.Promotion.Type.COUPON)
                            .setCoupon(promo.getStripeCouponId())
                            .build())
                    .setCode(promo.getCode());
            if (promo.getMaxUses() != null) {
                replacement.setMaxRedemptions((long) promo.getMaxUses());
            }
            if (promo.getExpiresAt() != null) {
                replacement.setExpiresAt(promo.getExpiresAt().atTime(LocalTime.MAX).toEpochSecond(ZoneOffset.UTC));
            }
            var created = stripeClient.promotionCodes().create(replacement.build());
            promo.replaceStripeIds(promo.getStripeCouponId(), created.getId());
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to update Stripe promotion code: " + ex.getMessage());
        }
    }

    private void archiveStripe(String promotionCodeId) {
        try {
            stripeClient.promotionCodes().update(
                    promotionCodeId,
                    PromotionCodeUpdateParams.builder().setActive(false).build()
            );
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to archive Stripe promotion code: " + ex.getMessage());
        }
    }

    private static RedeemPromoResponse toRedeemResponse(PromoCode promo, ProviderPromo claim) {
        return new RedeemPromoResponse(
                promo.getCode(),
                claim.getStatus(),
                promo.getKind(),
                promo.getValue(),
                claim.isSubscriptionApplied(),
                promo.getPlanInterval()
        );
    }

    private PromoResponse toResponse(PromoCode promo) {
        return new PromoResponse(
                promo.getId(),
                promo.getCode(),
                promo.getKind(),
                promo.getValue(),
                promo.isActive(),
                promo.getLimitType(),
                promo.getPlanInterval(),
                promo.getMaxUses(),
                promo.getExpiresAt(),
                providerPromoRepository.countByPromoId(promo.getId()),
                promo.getEmail()
        );
    }

    static boolean matchesPlan(PromoCode promo, String planCode, String billingInterval) {
        String target = promo.getPlanInterval() == null
                ? "month"
                : promo.getPlanInterval().trim().toLowerCase(Locale.ROOT);
        String interval = billingInterval == null ? "" : billingInterval.trim().toLowerCase(Locale.ROOT);
        if ("month".equals(interval) || "year".equals(interval)) {
            return target.equals(interval);
        }
        String code = planCode == null ? "" : planCode.trim().toUpperCase(Locale.ROOT);
        if ("YEARLY".equals(code) || code.contains("YEAR") || "ANNUAL".equals(code)) {
            return "year".equals(target);
        }
        return "month".equals(target);
    }

    private static String normalizeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Promo code is required.");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private static void requireProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
    }

    private record ValidatedPromo(
            String code,
            String kind,
            BigDecimal value,
            String limitType,
            String planInterval,
            Integer maxUses,
            LocalDate expiresAt,
            String email
    ) {
    }

    private record StripePromo(String couponId, String promotionCodeId) {
    }
}
