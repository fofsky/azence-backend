package com.agencecolis.logistics.service;

import com.agencecolis.logistics.domain.Handover;
import com.agencecolis.logistics.repo.HandoverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RecipientPickupPinService {

    private final SecureRandom random = new SecureRandom();
    private final HandoverRepository handoverRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String ensureForShipment(UUID shipmentId) {
        return handoverRepository.findById(shipmentId)
                .map(Handover::getRecipientPin)
                .orElseGet(() -> {
                    Handover created = new Handover(
                            shipmentId,
                            "IN_TRANSIT",
                            formatPin(),
                            null
                    );
                    handoverRepository.save(created);
                    return created.getRecipientPin();
                });
    }

    public String formatPin() {
        return String.format("%04d", random.nextInt(10_000));
    }
}