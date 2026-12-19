package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "provider_promos", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProviderPromo {

    @Id
    private UUID id;

    @Column(name = "provider_id", nullable = false, unique = true)
    private UUID providerId;

    @Column(name = "promo_id", nullable = false)
    private UUID promoId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "fee_waived", nullable = false)
    private boolean feeWaived;

    @Column(name = "subscription_applied", nullable = false)
    private boolean subscriptionApplied;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "granted_at")
    private Instant grantedAt;

    public ProviderPromo(UUID id, UUID providerId, UUID promoId) {
        this.id = id;
        this.providerId = providerId;
        this.promoId = promoId;
        this.status = "pending";
        this.feeWaived = true;
        this.subscriptionApplied = false;
        this.createdAt = Instant.now();
    }

    public void grant() {
        this.status = "granted";
        this.grantedAt = Instant.now();
    }

    public void markSubscriptionApplied() {
        this.subscriptionApplied = true;
    }

    public void consumeFeeWaiver() {
        this.feeWaived = false;
        if (this.subscriptionApplied) {
            this.status = "consumed";
        }
    }
}
