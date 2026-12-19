package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "subscription_plans", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class SubscriptionPlan {

    @Id
    @Column(length = 16)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "billing_interval", nullable = false, length = 16)
    private String interval;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "stripe_product_id")
    private String stripeProductId;

    @Column(name = "stripe_price_id")
    private String stripePriceId;

    public void apply(long amountCents, boolean enabled, String stripeProductId, String stripePriceId) {
        this.amountCents = amountCents;
        this.enabled = enabled;
        if (stripeProductId != null && !stripeProductId.isBlank()) {
            this.stripeProductId = stripeProductId;
        }
        if (stripePriceId != null && !stripePriceId.isBlank()) {
            this.stripePriceId = stripePriceId;
        }
    }
}
