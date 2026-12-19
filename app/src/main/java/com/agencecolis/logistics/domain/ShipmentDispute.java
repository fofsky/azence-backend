package com.agencecolis.logistics.domain;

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
@Table(name = "shipment_disputes", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipmentDispute {

    @Id
    private UUID id;

    @Column(name = "shipment_id", nullable = false, unique = true)
    private UUID shipmentId;

    @Column(name = "shipper_id", nullable = false)
    private UUID shipperId;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(nullable = false, length = 32)
    private String reason;

    @Column(nullable = false, length = 2000)
    private String explanation;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "closure_motif", length = 500)
    private String closureMotif;

    @Column(name = "refunded_amount_cents")
    private Long refundedAmountCents;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ShipmentDispute(
            UUID id,
            UUID shipmentId,
            UUID shipperId,
            UUID providerId,
            String reason,
            String explanation,
            Instant createdAt
    ) {
        this.id = id;
        this.shipmentId = shipmentId;
        this.shipperId = shipperId;
        this.providerId = providerId;
        this.reason = reason;
        this.explanation = explanation;
        this.status = "OPEN";
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void markInReview(Instant at) {
        this.status = "IN_REVIEW";
        this.updatedAt = at;
    }

    public void resolve(String motif, Instant at) {
        this.status = "RESOLVED";
        this.closureMotif = motif;
        this.updatedAt = at;
    }

    public void recordRefund(long amountCents, Instant at) {
        this.refundedAmountCents = amountCents;
        if (!"RESOLVED".equals(this.status)) {
            this.status = "RESOLVED";
        }
        this.updatedAt = at;
    }
}
