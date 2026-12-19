package com.agencecolis.messaging.domain;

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
@Table(name = "message_reports", schema = "messaging")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MessageReport {

    @Id
    private UUID id;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(name = "thread_id", nullable = false)
    private UUID threadId;

    @Column(name = "reporter_user_id", nullable = false)
    private UUID reporterUserId;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public MessageReport(
            UUID id,
            UUID messageId,
            UUID threadId,
            UUID reporterUserId,
            String reason,
            Instant createdAt
    ) {
        this.id = id;
        this.messageId = messageId;
        this.threadId = threadId;
        this.reporterUserId = reporterUserId;
        this.reason = reason;
        this.createdAt = createdAt;
    }
}