package com.agencecolis.notification.domain;

import com.agencecolis.notification.mail.DeliveryErrorSanitizer;
import com.agencecolis.notification.mail.EnvoySendResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deliveries", schema = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Delivery {

    @Id
    private UUID id;

    @Column(nullable = false, length = 64)
    private String template;

    @Column(name = "azence_event", length = 64)
    private String azenceEvent;

    @Column(nullable = false, length = 320)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DeliveryStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "template_slug", length = 128)
    private String templateSlug;

    @Column(name = "template_version", length = 32)
    private String templateVersion;

    @Column(name = "envoy_message_id", length = 128)
    private String envoyMessageId;

    @Column(name = "idempotency_key_hash", length = 64)
    private String idempotencyKeyHash;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    public Delivery(
            UUID id,
            String template,
            String azenceEvent,
            String recipient,
            DeliveryStatus status,
            Instant createdAt,
            String templateSlug,
            String templateVersion,
            String envoyMessageId,
            String idempotencyKeyHash,
            String errorMessage
    ) {
        this.id = id;
        this.template = template;
        this.azenceEvent = azenceEvent;
        this.recipient = recipient;
        this.status = status;
        this.createdAt = createdAt;
        this.templateSlug = templateSlug;
        this.templateVersion = templateVersion;
        this.envoyMessageId = envoyMessageId;
        this.idempotencyKeyHash = idempotencyKeyHash;
        this.errorMessage = errorMessage;
    }

    public void markSent() {
        this.status = DeliveryStatus.SENT;
        this.errorMessage = null;
    }

    public void markFailed(String message) {
        this.status = DeliveryStatus.FAILED;
        this.errorMessage = DeliveryErrorSanitizer.sanitize(message);
    }

    public void markSkipped() {
        this.status = DeliveryStatus.SKIPPED;
    }

    public void recordEnvoySuccess(String slug, EnvoySendResult result) {
        this.templateSlug = slug;
        this.templateVersion = result.templateVersion();
        this.envoyMessageId = result.messageId();
        this.status = DeliveryStatus.SENT;
        this.errorMessage = null;
    }

    public void recordEnvoyAttempt(String slug, String error) {
        this.templateSlug = slug;
        this.errorMessage = DeliveryErrorSanitizer.sanitize(error);
    }
}