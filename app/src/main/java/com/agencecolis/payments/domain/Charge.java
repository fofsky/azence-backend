package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "charges", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Charge {

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, unique = true)
    private UUID requestId;

    @Column(name = "provider_id")
    private UUID providerId;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "stripe_payment_intent_id", unique = true, length = 64)
    private String stripePaymentIntentId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "refunded_amount_cents")
    private Long refundedAmountCents;

    public void updateStatus(String status) {
        this.status = status;
    }

    public void attachPaymentIntent(String paymentIntentId, String status) {
        this.stripePaymentIntentId = paymentIntentId;
        this.status = status;
    }

    public boolean hasRefund() {
        return refundedAmountCents != null && refundedAmountCents > 0;
    }

    public void recordRefund(long amountCents) {
        this.refundedAmountCents = amountCents;
        if (amountCents >= this.amountCents) {
            this.status = "refunded";
        } else {
            this.status = "partially_refunded";
        }
    }
}
