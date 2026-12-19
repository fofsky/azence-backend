package com.agencecolis.identity.messaging;

import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IdentityEventPublisher {

    private final ApplicationEventPublisher events;

    public void userRegistered(IdentityEvents.UserRegistered event) {
        events.publishEvent(event);
    }

    public void passwordResetRequested(IdentityEvents.PasswordResetRequested event) {
        events.publishEvent(event);
    }

    public void adminInviteRequested(IdentityEvents.AdminInviteRequested event) {
        events.publishEvent(event);
    }
}
