package com.agencecolis.notification.messaging;

import com.agencecolis.notification.service.NotificationService;
import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationUserRegisteredListener {

    private final NotificationService notificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserRegistered(IdentityEvents.UserRegistered event) {
        log.info("Received user registered event for {}", event.email());
        notificationService.sendWelcome(event);
    }
}
