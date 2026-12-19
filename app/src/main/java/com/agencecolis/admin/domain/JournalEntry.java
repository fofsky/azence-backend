package com.agencecolis.admin.domain;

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
@Table(name = "journal_entries", schema = "admin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JournalEntry {

    @Id
    private UUID id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "operator_label", nullable = false, length = 160)
    private String operatorLabel;

    @Column(nullable = false, length = 32)
    private String action;

    @Column(name = "target_label", nullable = false, length = 240)
    private String targetLabel;

    @Column(name = "target_path", length = 240)
    private String targetPath;

    public JournalEntry(
            UUID id,
            Instant occurredAt,
            String operatorLabel,
            String action,
            String targetLabel,
            String targetPath
    ) {
        this.id = id;
        this.occurredAt = occurredAt;
        this.operatorLabel = operatorLabel == null ? "" : operatorLabel.trim();
        this.action = action;
        this.targetLabel = targetLabel;
        this.targetPath = targetPath;
    }
}