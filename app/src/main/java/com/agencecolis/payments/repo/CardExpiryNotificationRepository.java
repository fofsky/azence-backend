package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.CardExpiryNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CardExpiryNotificationRepository extends JpaRepository<CardExpiryNotification, UUID> {

    boolean existsByAgencyIdAndPaymentMethodIdAndExpYearAndExpMonth(
            UUID agencyId,
            String paymentMethodId,
            int expYear,
            int expMonth
    );

    default void record(UUID agencyId, String paymentMethodId, int expYear, int expMonth) {
        save(new CardExpiryNotification(
                UUID.randomUUID(),
                agencyId,
                paymentMethodId,
                expYear,
                expMonth,
                java.time.Instant.now()
        ));
    }
}