package com.agencecolis.notification.messaging;

import com.agencecolis.notification.service.NotificationService;
import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class AdminInviteListener {

    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvite(IdentityEvents.AdminInviteRequested event) {
        notificationService.sendAdminInvite(event);
    }
}
