package com.agencecolis.logistics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipper_blocked_providers", schema = "logistics")
@IdClass(ShipperBlockedProvider.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipperBlockedProvider {

    @Id
    @Column(name = "shipper_user_id", nullable = false)
    private UUID shipperUserId;

    @Id
    @Column(name = "provider_profile_id", nullable = false)
    private UUID providerProfileId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ShipperBlockedProvider(UUID shipperUserId, UUID providerProfileId, Instant createdAt) {
        this.shipperUserId = shipperUserId;
        this.providerProfileId = providerProfileId;
        this.createdAt = createdAt;
    }

    public record Key(UUID shipperUserId, UUID providerProfileId) implements Serializable {
    }
}