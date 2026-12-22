package com.agencecolis.notification.repo;

import com.agencecolis.notification.domain.Delivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByAzenceEventAndRecipientAndIdempotencyKeyHash(
            String azenceEvent,
            String recipient,
            String idempotencyKeyHash
    );
}
