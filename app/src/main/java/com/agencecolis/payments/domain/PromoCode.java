package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "promo_codes", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PromoCode {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @Column(name = "limit_type", nullable = false, length = 16)
    private String limitType;

    @Column(name = "plan_interval", nullable = false, length = 16)
    private String planInterval;

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(name = "expires_at")
    private LocalDate expiresAt;

    private String email;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "used_count", nullable = false)
    private int usedCount;

    @Column(name = "stripe_coupon_id", nullable = false, length = 64)
    private String stripeCouponId;

    @Column(name = "stripe_promotion_code_id", nullable = false, unique = true, length = 64)
    private String stripePromotionCodeId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public PromoCode(
            UUID id,
            String code,
            String kind,
            BigDecimal value,
            String limitType,
            String planInterval,
            Integer maxUses,
            LocalDate expiresAt,
            String email,
            String stripeCouponId,
            String stripePromotionCodeId
    ) {
        this.id = id;
        this.code = code;
        this.kind = kind;
        this.value = value;
        this.limitType = limitType;
        this.planInterval = planInterval;
        this.maxUses = maxUses;
        this.expiresAt = expiresAt;
        this.email = email;
        this.active = true;
        this.usedCount = 0;
        this.stripeCouponId = stripeCouponId;
        this.stripePromotionCodeId = stripePromotionCodeId;
        this.createdAt = Instant.now();
    }

    public void rename(String code) {
        this.code = code;
    }

    public void applyLimits(Integer maxUses, LocalDate expiresAt, String email, String planInterval) {
        this.maxUses = maxUses;
        this.expiresAt = expiresAt;
        this.email = email;
        this.planInterval = planInterval;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void incrementUsed() {
        this.usedCount += 1;
    }

    public void decrementUsed() {
        if (this.usedCount > 0) {
            this.usedCount -= 1;
        }
    }

    public void replaceStripeIds(String stripeCouponId, String stripePromotionCodeId) {
        this.stripeCouponId = stripeCouponId;
        this.stripePromotionCodeId = stripePromotionCodeId;
    }
}
