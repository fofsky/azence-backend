package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.ConnectAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConnectAccountRepository extends JpaRepository<ConnectAccount, UUID> {

    Optional<ConnectAccount> findByProviderId(UUID providerId);

    List<ConnectAccount> findByProviderIdIn(Collection<UUID> providerIds);

    Optional<ConnectAccount> findByStripeAccountId(String stripeAccountId);
}
