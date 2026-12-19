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
@Table(name = "shop_views", schema = "provider")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopView {

    @Id
    private UUID id;

    @Column(name = "profile_id", nullable = false)
    private UUID profileId;

    @Column(name = "viewed_at", nullable = false)
    private Instant viewedAt;

    public ShopView(UUID id, UUID profileId, Instant viewedAt) {
        this.id = id;
        this.profileId = profileId;
        this.viewedAt = viewedAt;
    }
}
