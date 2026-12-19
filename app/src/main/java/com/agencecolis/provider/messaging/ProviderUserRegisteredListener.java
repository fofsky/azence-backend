package com.agencecolis.provider.messaging;

import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.IdentityEvents;
import com.agencecolis.provider.service.ProfileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProviderUserRegisteredListener {

    private final ProfileService profileService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserRegistered(IdentityEvents.UserRegistered event) {
        if (event.role() != Role.PROVIDER) {
            return;
        }
        log.info("Creating provider profile for user {}", event.userId());
        profileService.createFromRegistration(event);
    }
}
