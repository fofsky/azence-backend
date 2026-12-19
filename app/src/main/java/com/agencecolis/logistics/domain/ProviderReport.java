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
@Table(name = "provider_reports", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProviderReport {

    @Id
    private UUID id;

    @Column(name = "provider_profile_id", nullable = false)
    private UUID providerProfileId;

    @Column(name = "reporter_user_id", nullable = false)
    private UUID reporterUserId;

    @Column(name = "reason_code", nullable = false, length = 64)
    private String reasonCode;

    @Column(nullable = false, columnDefinition = "text")
    private String explanation;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ProviderReport(
            UUID id,
            UUID providerProfileId,
            UUID reporterUserId,
            String reasonCode,
            String explanation,
            Instant createdAt
    ) {
        this.id = id;
        this.providerProfileId = providerProfileId;
        this.reporterUserId = reporterUserId;
        this.reasonCode = reasonCode;
        this.explanation = explanation;
        this.createdAt = createdAt;
    }
}