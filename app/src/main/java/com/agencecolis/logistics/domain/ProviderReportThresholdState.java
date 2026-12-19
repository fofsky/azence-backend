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
@Table(name = "provider_report_threshold_state", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProviderReportThresholdState {

    @Id
    @Column(name = "provider_profile_id")
    private UUID providerProfileId;

    @Column(name = "warning_sent_at")
    private Instant warningSentAt;

    @Column(name = "auto_suspended_at")
    private Instant autoSuspendedAt;

    public ProviderReportThresholdState(UUID providerProfileId) {
        this.providerProfileId = providerProfileId;
    }

    public void markWarningSent(Instant at) {
        this.warningSentAt = at;
    }

    public void clearWarningSent() {
        this.warningSentAt = null;
    }

    public void markAutoSuspended(Instant at) {
        this.autoSuspendedAt = at;
    }
}