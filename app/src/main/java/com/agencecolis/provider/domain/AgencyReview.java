package com.agencecolis.provider.domain;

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
@Table(name = "reviews", schema = "provider")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AgencyReview {

    @Id
    private UUID id;

    @Column(name = "profile_id", nullable = false)
    private UUID profileId;

    @Column(name = "author_user_id", nullable = false)
    private UUID authorUserId;

    @Column(name = "author_label", nullable = false, length = 80)
    private String authorLabel;

    @Column(nullable = false)
    private int rating;

    @Column(nullable = false, length = 500)
    private String comment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AgencyReview(
            UUID id,
            UUID profileId,
            UUID authorUserId,
            String authorLabel,
            int rating,
            String comment,
            Instant createdAt
    ) {
        this.id = id;
        this.profileId = profileId;
        this.authorUserId = authorUserId;
        this.authorLabel = authorLabel;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = createdAt;
    }

    public void revise(String authorLabel, int rating, String comment, Instant createdAt) {
        this.authorLabel = authorLabel;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = createdAt;
    }
}
