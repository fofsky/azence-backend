package com.agencecolis.logistics.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "requests", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParcelRequest {

    @Id
    private UUID id;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "shipper_id", nullable = false)
    private UUID shipperId;

    @Column(nullable = false, length = 120)
    private String content;

    @Column(name = "weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal weightKg;

    @Column(nullable = false, length = 300)
    private String note;

    @Column(name = "price_per_kg_cents", nullable = false)
    private long pricePerKgCents;

    @Column(name = "amount_cents")
    private Long amountCents;

    @Column(name = "weight_confirmed_at")
    private Instant weightConfirmedAt;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "refusal_reason", length = 500)
    private String refusalReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "request_photos", schema = "logistics", joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "object_key", nullable = false, length = 255)
    private List<String> photoKeys = new ArrayList<>();

    public ParcelRequest(
            UUID id,
            UUID tripId,
            UUID shipperId,
            String content,
            BigDecimal weightKg,
            String note,
            long pricePerKgCents,
            List<String> photoKeys
    ) {
        this.id = id;
        this.tripId = tripId;
        this.shipperId = shipperId;
        this.content = content;
        this.weightKg = weightKg;
        this.note = note == null ? "" : note;
        this.pricePerKgCents = pricePerKgCents;
        this.status = "pending";
        this.createdAt = Instant.now();
        this.photoKeys = photoKeys == null ? new ArrayList<>() : new ArrayList<>(photoKeys);
    }

    public void accept(long amountCents) {
        this.status = "accepted";
        this.amountCents = amountCents;
    }

    public void revise(String content, BigDecimal weightKg, String note, long pricePerKgCents, Long amountCents) {
        this.content = content;
        this.weightKg = weightKg;
        this.note = note == null ? "" : note;
        this.pricePerKgCents = pricePerKgCents;
        if (amountCents != null) {
            this.amountCents = amountCents;
        }
    }

    public void refuse(String reason) {
        this.status = "refused";
        this.refusalReason = reason == null ? "" : reason.trim();
    }

    public boolean isWeightConfirmed() {
        return weightConfirmedAt != null;
    }

    public void confirmWeight(Instant at) {
        this.weightConfirmedAt = at;
    }

    public void clearWeightConfirmation() {
        this.weightConfirmedAt = null;
    }
}
