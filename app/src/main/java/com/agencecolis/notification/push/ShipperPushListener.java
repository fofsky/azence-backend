package com.agencecolis.notification.push;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.notification.service.NotificationService;
import com.agencecolis.platform.messaging.LogisticsEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class ShipperPushListener {

    private final PushNotifier pushNotifier;
    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPush(ShipperPush event) {
        pushNotifier.send(event.userId(), event.title(), event.body(), event.path());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRequestAccepted(LogisticsEvents.RequestAccepted event) {
        pushNotifier.send(
                event.shipperId(),
                "Demande acceptée",
                "L'agence a accepté votre demande.",
                "/request/" + event.requestId()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onShipmentStep(LogisticsEvents.ShipmentStepUpdated event) {
        Copy copy = copyFor(event.step());
        if (copy == null || event.requestId() == null) {
            return;
        }
        ParcelRequest request = parcelRequestRepository.findById(event.requestId()).orElse(null);
        if (request == null) {
            return;
        }
        pushNotifier.send(
                request.getShipperId(),
                copy.title(),
                copy.body(),
                "/shipment/" + event.shipmentId()
        );
        if ("ARRIVED".equals(event.step())) {
            notifyShipperByEmail(request, event.trackingCode());
        }
    }

    private void notifyShipperByEmail(ParcelRequest request, String trackingCode) {
        User shipper = userRepository.findById(request.getShipperId()).orElse(null);
        if (shipper == null || shipper.getEmail() == null || shipper.getEmail().isBlank()) {
            return;
        }
        String destination = tripRepository.findById(request.getTripId())
                .map(Trip::getDestinationCity)
                .orElse("");
        notificationService.sendParcelArrived(shipper.getEmail(), trackingCode, destination);
    }

    record Copy(String title, String body) {
    }

    static Copy copyFor(String step) {
        if (step == null) {
            return null;
        }
        return switch (step) {
            case "DEPOSITED" -> new Copy("Colis déposé", "Votre colis a été réceptionné.");
            case "IN_TRANSIT" -> new Copy("Colis en transit", "Votre colis est en route.");
            case "ARRIVED" -> new Copy("Colis arrivé", "Le code de retrait est dans le suivi.");
            case "DELIVERED" -> new Copy("Colis remis", "Votre colis a été remis. Le code de retrait est dans le suivi.");
            default -> null;
        };
    }
}
