package com.agencecolis.media.domain;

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
@Table(name = "stored_objects", schema = "media")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoredObject {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 32)
    private String purpose;

    @Column(name = "object_key", nullable = false, unique = true, length = 255)
    private String objectKey;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "completed_at")
    private Instant completedAt;

    public StoredObject(UUID id, UUID ownerId, String purpose, String objectKey, String contentType, long sizeBytes) {
        this.id = id;
        this.ownerId = ownerId;
        this.purpose = purpose;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
    }

    public void markCompleted() {
        this.completedAt = Instant.now();
    }

    public boolean isCompleted() {
        return completedAt != null;
    }
}
