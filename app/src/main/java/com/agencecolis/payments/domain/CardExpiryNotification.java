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
@Table(name = "card_expiry_notifications", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CardExpiryNotification {

    @Id
    private UUID id;

    @Column(name = "agency_id", nullable = false)
    private UUID agencyId;

    @Column(name = "payment_method_id", nullable = false, length = 64)
    private String paymentMethodId;

    @Column(name = "exp_year", nullable = false)
    private int expYear;

    @Column(name = "exp_month", nullable = false)
    private int expMonth;

    @Column(name = "notified_at", nullable = false)
    private Instant notifiedAt;

    public CardExpiryNotification(UUID id, UUID agencyId, String paymentMethodId, int expYear, int expMonth, Instant notifiedAt) {
        this.id = id;
        this.agencyId = agencyId;
        this.paymentMethodId = paymentMethodId;
        this.expYear = expYear;
        this.expMonth = expMonth;
        this.notifiedAt = notifiedAt;
    }
}