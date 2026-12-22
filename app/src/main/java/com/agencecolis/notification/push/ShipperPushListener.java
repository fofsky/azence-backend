package com.agencecolis.notification.push;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.mail.ArrivalDateZoneResolver;
import com.agencecolis.notification.mail.AzenceEmailLocale;
import com.agencecolis.notification.mail.AzenceEmailLocaleResolver;
import com.agencecolis.notification.mail.EmailVariableFormatter;
import com.agencecolis.notification.mail.MailDispatchGuard;
import com.agencecolis.notification.service.NotificationService;
import com.agencecolis.platform.messaging.LogisticsEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class ShipperPushListener {

    private final PushNotifier pushNotifier;
    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final NotifyProperties notifyProperties;
    private final MailDispatchGuard mailDispatchGuard;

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
            notifyShipperByEmail(request, event);
        }
    }

    private void notifyShipperByEmail(ParcelRequest request, LogisticsEvents.ShipmentStepUpdated event) {
        User shipper = userRepository.findById(request.getShipperId()).orElse(null);
        if (shipper == null || shipper.getEmail() == null || shipper.getEmail().isBlank()) {
            return;
        }
        Trip trip = tripRepository.findById(request.getTripId()).orElse(null);
        String destination = trip == null ? "" : EmailVariableFormatter.textOrEmpty(trip.getDestinationCity());
        String origin = trip == null ? "" : EmailVariableFormatter.textOrEmpty(trip.getDepartureCity());
        String trajet = origin.isBlank() || destination.isBlank()
                ? destination
                : origin + " → " + destination;
        String agence = trip == null ? "" : userRepository.findById(trip.getProviderId())
                .map(User::getDisplayName)
                .map(EmailVariableFormatter::textOrEmpty)
                .orElse("");
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String agencyCountry = trip == null ? null : userRepository.findById(trip.getProviderId())
                .map(User::getPhoneCountryIso)
                .orElse(null);
        ZoneId arrivalZone = ArrivalDateZoneResolver.resolve(destination, origin, agencyCountry);
        String arrivedAt = EmailVariableFormatter.formatDateOnly(Instant.now(), arrivalZone, locale);
        String appBase = notifyProperties.appPublicUrl() == null ? "https://azence.io" : notifyProperties.appPublicUrl().trim();
        while (appBase.endsWith("/")) {
            appBase = appBase.substring(0, appBase.length() - 1);
        }
        String lien = appBase + "/shipment/" + event.shipmentId();
        if (!mailDispatchGuard.allowsCustomerFacingUrl(lien, "APP_PUBLIC_URL")) {
            return;
        }
        notificationService.sendParcelArrived(new NotificationService.ParcelArrivedMailRequest(
                event.shipmentId(),
                event.requestId(),
                event.stepEventId(),
                shipper.getId(),
                shipper.getEmail(),
                EmailVariableFormatter.textOrEmpty(event.trackingCode()),
                agence,
                destination,
                arrivedAt,
                trajet,
                lien
        ));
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