package com.agencecolis.provider.messaging;

import com.agencecolis.platform.messaging.ProviderEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProviderEventPublisher {

    private final ApplicationEventPublisher events;

    public void verificationUpdated(ProviderEvents.VerificationUpdated event) {
        events.publishEvent(event);
    }
}
