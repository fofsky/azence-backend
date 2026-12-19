package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "subscription_grants", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionGrant {

    @Id
    private UUID id;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(nullable = false, length = 16)
    private String plan;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "started_on", nullable = false)
    private LocalDate startedOn;

    @Column(name = "ended_on", nullable = false)
    private LocalDate endedOn;

    @Column(nullable = false)
    private boolean refunded;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public SubscriptionGrant(
            UUID id,
            UUID providerId,
            String plan,
            long amountCents,
            LocalDate startedOn,
            LocalDate endedOn,
            Instant createdAt
    ) {
        this.id = id;
        this.providerId = providerId;
        this.plan = plan;
        this.amountCents = amountCents;
        this.startedOn = startedOn;
        this.endedOn = endedOn;
        this.refunded = false;
        this.createdAt = createdAt;
    }

    public void markRefunded() {
        this.refunded = true;
    }
}
