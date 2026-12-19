package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.ShipperBlockedProvider;
import com.agencecolis.logistics.domain.ShipperBlockedProvider.Key;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShipperBlockedProviderRepository extends JpaRepository<ShipperBlockedProvider, Key> {

    List<ShipperBlockedProvider> findByShipperUserIdOrderByCreatedAtDesc(UUID shipperUserId);

    boolean existsByShipperUserIdAndProviderProfileId(UUID shipperUserId, UUID providerProfileId);
}