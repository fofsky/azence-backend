package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    Optional<Subscription> findFirstByCustomerIdOrderByRenewalAtDesc(UUID customerId);

    List<Subscription> findByCustomerIdIn(Collection<UUID> customerIds);
}
