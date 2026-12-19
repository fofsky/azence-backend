package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    Optional<Customer> findByProviderId(UUID providerId);

    List<Customer> findByProviderIdIn(Collection<UUID> providerIds);

    Optional<Customer> findByStripeCustomerId(String stripeCustomerId);
}
