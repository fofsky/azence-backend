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
@Table(name = "request_contests", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestContest {

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, unique = true)
    private UUID requestId;

    @Column(name = "shipper_id", nullable = false)
    private UUID shipperId;

    @Column(nullable = false, columnDefinition = "text")
    private String explanation;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public RequestContest(UUID id, UUID requestId, UUID shipperId, String explanation, Instant createdAt) {
        this.id = id;
        this.requestId = requestId;
        this.shipperId = shipperId;
        this.explanation = explanation;
        this.createdAt = createdAt;
    }
}