package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.SubscriptionGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SubscriptionGrantRepository extends JpaRepository<SubscriptionGrant, UUID> {

    List<SubscriptionGrant> findByProviderIdIn(Collection<UUID> providerIds);

    List<SubscriptionGrant> findByProviderIdAndIdIn(UUID providerId, Collection<UUID> ids);
}
