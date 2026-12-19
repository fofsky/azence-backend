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
@Table(name = "shipments", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment {

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, unique = true)
    private UUID requestId;

    @Column(name = "tracking_code", nullable = false, unique = true, length = 40)
    private String trackingCode;

    @Column(nullable = false)
    private boolean paid;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "current_step", length = 16)
    private String currentStep;

    public Shipment(UUID id, UUID requestId, String trackingCode) {
        this.id = id;
        this.requestId = requestId;
        this.trackingCode = trackingCode;
        this.paid = false;
        this.currentStep = "CREATED";
    }

    public void markPaid() {
        if (this.paidAt == null) {
            this.paidAt = Instant.now();
        }
        this.paid = true;
    }

    public void advanceTo(String step) {
        this.currentStep = step;
    }
}
