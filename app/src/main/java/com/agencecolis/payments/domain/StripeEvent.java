package com.agencecolis.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "stripe_events", schema = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StripeEvent {

    @Id
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(nullable = false, length = 80)
    private String type;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column
    private Boolean livemode;

    @Column(name = "object_id", length = 128)
    private String objectId;

    @Column(name = "email_status", nullable = false, length = 24)
    private String emailStatus;

    public StripeEvent(String eventId, String type, Instant receivedAt, Boolean livemode, String objectId) {
        this.eventId = eventId;
        this.type = type;
        this.receivedAt = receivedAt;
        this.livemode = livemode;
        this.objectId = objectId;
        this.emailStatus = "pending";
    }

    public void markEmailSent() {
        this.emailStatus = "sent";
    }

    public void markEmailSkipped() {
        this.emailStatus = "skipped";
    }

    public void markEmailFailed() {
        this.emailStatus = "failed";
    }

    public void markEmailNotApplicable() {
        this.emailStatus = "na";
    }

    public void markEmailNoReceipt() {
        this.emailStatus = "no_receipt";
    }
}