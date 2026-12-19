package com.agencecolis.logistics.messaging;

import com.agencecolis.logistics.service.TripService;
import com.agencecolis.platform.messaging.ProviderEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class VerificationUpdatedListener {

    private final TripService tripService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVerificationUpdated(ProviderEvents.VerificationUpdated event) {
        boolean verified = "verified".equalsIgnoreCase(event.status());
        log.info("Updating trips verification flag for provider {} -> {}", event.providerId(), verified);
        tripService.markProviderVerified(event.providerId(), verified);
    }
}
