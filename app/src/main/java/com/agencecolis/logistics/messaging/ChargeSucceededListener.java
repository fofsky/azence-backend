package com.agencecolis.logistics.messaging;

import com.agencecolis.logistics.service.ShipmentService;
import com.agencecolis.platform.messaging.PaymentEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChargeSucceededListener {

    private final ShipmentService shipmentService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onChargeSucceeded(PaymentEvents.ChargeSucceeded event) {
        log.info("Marking shipment paid for request {}", event.requestId());
        shipmentService.markPaidForRequest(event.requestId());
    }
}
