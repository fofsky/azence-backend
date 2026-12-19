package com.agencecolis.notification.push;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ShipperPushPublisher {

    private final ApplicationEventPublisher events;

    public void notify(UUID userId, String title, String body, String path) {
        if (userId == null) {
            return;
        }
        events.publishEvent(new ShipperPush(userId, title, body, path));
    }
}
