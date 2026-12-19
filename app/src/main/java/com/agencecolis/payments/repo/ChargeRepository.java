package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.Charge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChargeRepository extends JpaRepository<Charge, UUID> {

    Optional<Charge> findByRequestId(UUID requestId);

    Optional<Charge> findByStripePaymentIntentId(String stripePaymentIntentId);

    List<Charge> findByProviderIdAndStatusOrderByIdDesc(UUID providerId, String status);

    @Query("""
            select coalesce(sum(c.amountCents), 0) from Charge c
            where c.providerId = :providerId and c.status = 'succeeded' and c.currency = :currency
            """)
    long sumSucceededForProvider(@Param("providerId") UUID providerId, @Param("currency") String currency);
}
