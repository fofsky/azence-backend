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
@Table(name = "dispute_notes", schema = "admin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DisputeNote {

    @Id
    private UUID id;

    @Column(name = "dispute_id", nullable = false)
    private UUID disputeId;

    @Column(name = "author_label", nullable = false, length = 160)
    private String authorLabel;

    @Column(nullable = false, length = 1000)
    private String body;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public DisputeNote(UUID id, UUID disputeId, String authorLabel, String body, Instant createdAt) {
        this.id = id;
        this.disputeId = disputeId;
        this.authorLabel = authorLabel == null ? "" : authorLabel.trim();
        this.body = body;
        this.createdAt = createdAt;
    }
}