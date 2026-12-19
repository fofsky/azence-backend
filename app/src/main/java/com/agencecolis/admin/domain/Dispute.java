package com.agencecolis.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "disputes", schema = "admin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Dispute {

    @Id
    private UUID id;

    @Column(nullable = false, length = 32)
    private String kind;

    @Column(nullable = false, length = 240)
    private String subject;

    @Column(nullable = false, length = 500)
    private String summary;

    @Column(name = "shipper_id", nullable = false)
    private UUID shipperId;

    @Column(name = "provider_profile_id", nullable = false)
    private UUID providerProfileId;

    @Column(name = "target_label", nullable = false, length = 240)
    private String targetLabel;

    @Column(name = "target_path", length = 240)
    private String targetPath;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 32)
    private String decision;

    @Column(name = "refund_payer", length = 16)
    private String refundPayer;

    @Column(name = "close_reason", length = 500)
    private String closeReason;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "shipment_dispute_id")
    private UUID shipmentDisputeId;

    @Column(name = "contested_request_id")
    private UUID contestedRequestId;

    @Column(name = "reported_message_id")
    private UUID reportedMessageId;

    @Column(name = "agency_resolved_at")
    private Instant agencyResolvedAt;

    @Column(name = "agency_closure_motif", length = 500)
    private String agencyClosureMotif;

    @Column(name = "agency_refund_amount_cents")
    private Long agencyRefundAmountCents;

    @Column(name = "admin_oversight_until")
    private Instant adminOversightUntil;

    public Dispute(
            UUID id,
            String kind,
            String subject,
            String summary,
            UUID shipperId,
            UUID providerProfileId,
            String targetLabel,
            String targetPath,
            Instant openedAt
    ) {
        this.id = id;
        this.kind = kind;
        this.subject = subject;
        this.summary = summary;
        this.shipperId = shipperId;
        this.providerProfileId = providerProfileId;
        this.targetLabel = targetLabel;
        this.targetPath = targetPath;
        this.status = "open";
        this.openedAt = openedAt;
    }

    public void linkShipmentDispute(UUID shipmentDisputeId) {
        this.shipmentDisputeId = shipmentDisputeId;
    }

    public void linkContestedRequest(UUID contestedRequestId) {
        this.contestedRequestId = contestedRequestId;
    }

    public void linkReportedMessage(UUID reportedMessageId) {
        this.reportedMessageId = reportedMessageId;
    }

    public void recordAgencyResolution(Instant resolvedAt, String motif, Long refundCents) {
        if (motif != null && !motif.isBlank()) {
            this.agencyClosureMotif = motif.trim();
        }
        if (refundCents != null) {
            this.agencyRefundAmountCents = refundCents;
        }
        if ("closed".equalsIgnoreCase(status)) {
            return;
        }
        boolean firstAgencyVerdict = this.agencyResolvedAt == null;
        if (firstAgencyVerdict) {
            this.agencyResolvedAt = resolvedAt;
        }
        if ("agency_resolved".equalsIgnoreCase(status)) {
            return;
        }
        this.status = "agency_resolved";
        this.adminOversightUntil = resolvedAt.plus(7, ChronoUnit.DAYS);
    }

    public void takeCharge() {
        if ("closed".equalsIgnoreCase(status)) {
            return;
        }
        if ("agency_resolved".equalsIgnoreCase(status)) {
            this.adminOversightUntil = null;
        }
        this.status = "progress";
    }

    public boolean applyOversightExpiry(Instant now) {
        if (!"agency_resolved".equalsIgnoreCase(status)) {
            return false;
        }
        if (adminOversightUntil == null || !now.isAfter(adminOversightUntil)) {
            return false;
        }
        this.status = "closed";
        String motif = agencyClosureMotif;
        if (motif == null || motif.isBlank()) {
            motif = "Décision agence";
        }
        this.closeReason = motif;
        if (agencyRefundAmountCents != null && agencyRefundAmountCents > 0) {
            this.decision = "refund";
            this.refundPayer = "agency";
        }
        return true;
    }

    public void close(String decision, String refundPayer, String closeReason) {
        this.status = "closed";
        this.decision = decision;
        this.refundPayer = refundPayer;
        this.closeReason = closeReason;
        this.adminOversightUntil = null;
    }

    public void recordAdminStripeRefund(long amountCents) {
        if (amountCents > 0) {
            this.agencyRefundAmountCents = amountCents;
        }
    }
}