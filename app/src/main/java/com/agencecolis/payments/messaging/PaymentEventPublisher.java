package com.agencecolis.payments.messaging;

import com.agencecolis.platform.messaging.PaymentEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final ApplicationEventPublisher events;

    public void chargeSucceeded(PaymentEvents.ChargeSucceeded event) {
        events.publishEvent(event);
    }

    public void subscriptionUpdated(PaymentEvents.SubscriptionUpdated event) {
        events.publishEvent(event);
    }
}
