package com.agencecolis.logistics.messaging;

import com.agencecolis.platform.messaging.LogisticsEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LogisticsEventPublisher {

    private final ApplicationEventPublisher events;

    public void requestAccepted(LogisticsEvents.RequestAccepted event) {
        events.publishEvent(event);
    }

    public void shipmentStepUpdated(LogisticsEvents.ShipmentStepUpdated event) {
        events.publishEvent(event);
    }
}
