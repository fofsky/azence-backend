package com.agencecolis.messaging.messaging;

import com.agencecolis.messaging.service.MessagingService;
import com.agencecolis.platform.messaging.LogisticsEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class RequestAcceptedListener {

    private final MessagingService messagingService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRequestAccepted(LogisticsEvents.RequestAccepted event) {
        log.info("Opening shipment chat between shipper {} and provider {}", event.shipperId(), event.providerId());
        messagingService.ensureShipmentThread(event.shipmentId(), event.shipperId(), event.providerId());
    }
}
