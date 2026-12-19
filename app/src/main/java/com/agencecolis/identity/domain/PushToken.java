package com.agencecolis.identity.domain;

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
@Table(name = "push_tokens", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PushToken {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String token;

    @Column(nullable = false, length = 16)
    private String platform;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public PushToken(UUID id, UUID userId, String token, String platform, Instant updatedAt) {
        this.id = id;
        this.userId = userId;
        this.token = token;
        this.platform = platform;
        this.updatedAt = updatedAt;
    }

    public void reassign(UUID userId, String platform, Instant updatedAt) {
        this.userId = userId;
        this.platform = platform;
        this.updatedAt = updatedAt;
    }
}
