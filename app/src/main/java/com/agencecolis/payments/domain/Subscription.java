package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscriptions", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Subscription {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(nullable = false, length = 16)
    private String plan;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "renewal_at")
    private Instant renewalAt;

    @Column(nullable = false)
    private boolean refunded;

    public void update(String plan, String status, Instant renewalAt) {
        this.plan = plan;
        this.status = status;
        this.renewalAt = renewalAt;
    }

    public void markRefunded() {
        this.refunded = true;
        this.status = "inactive";
    }
}
