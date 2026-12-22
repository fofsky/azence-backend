package com.agencecolis.logistics.service;

import com.agencecolis.identity.AccountLabels;
import com.agencecolis.identity.ShipperNames;
import com.agencecolis.logistics.domain.Handover;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.messaging.LogisticsEventPublisher;
import com.agencecolis.logistics.repo.HandoverRepository;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.LogisticsEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HandoverService {

    private final SecureRandom random = new SecureRandom();

    private final TripRepository tripRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final HandoverRepository handoverRepository;
    private final ShipperNames shipperNames;
    private final AccountLabels accountLabels;
    private final LogisticsEventPublisher eventPublisher;

    @Transactional
    public List<HandoverView> list(JwtPrincipal principal) {
        requireAgency(principal);
        return views(load(principal.id()));
    }

    @Transactional
    public HandoverStats stats(JwtPrincipal principal) {
        requireAgency(principal);
        AgencyParcels parcels = load(principal.id());
        List<HandoverView> rows = views(parcels);
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        Instant startToday = today.atStartOfDay(zone).toInstant();
        Instant startTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();
        Instant startMonth = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
        long inTransit = parcels.paid().stream()
                .filter(row -> !arrivedOrDelivered(row.shipment().getCurrentStep()))
                .count();
        long arrived = rows.stream()
                .filter(row -> "READY_FOR_PICKUP".equals(row.status()))
                .count();
        long agencyToday = rows.stream()
                .filter(row -> agencyDeliveryBetween(row, startToday, startTomorrow))
                .count();
        long agencyMonth = rows.stream()
                .filter(row -> agencyDeliveryBetween(row, startMonth, startTomorrow))
                .count();
        long travelerSynced = rows.stream()
                .filter(row -> "TRAVELER_DIRECT".equals(row.handoverMode()) && "DELIVERED".equals(row.status()))
                .count();
        return new HandoverStats(inTransit, arrived, agencyToday, agencyMonth, travelerSynced);
    }

    @Transactional
    public HandoverView confirm(JwtPrincipal principal, ConfirmRequest request) {
        requireAgency(principal);
        if (request == null || request.parcelId() == null || request.parcelId().isBlank()) {
            throw new BadRequestException("Parcel not found.");
        }
        String suppliedPin = request.recipientPin() == null ? "" : request.recipientPin().trim();
        UUID shipmentId;
        try {
            shipmentId = UUID.fromString(request.parcelId().trim());
        } catch (IllegalArgumentException ex) {
            throw new NotFoundException("Parcel not found.");
        }
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Parcel not found."));
        if (!shipment.isPaid()) {
            throw new NotFoundException("Parcel not found.");
        }
        ParcelRequest parcel = parcelRequestRepository.findById(shipment.getRequestId())
                .orElseThrow(() -> new NotFoundException("Parcel not found."));
        Trip trip = tripRepository.findById(parcel.getTripId())
                .orElseThrow(() -> new NotFoundException("Parcel not found."));
        if (!trip.getProviderId().equals(principal.id())) {
            throw new NotFoundException("Parcel not found.");
        }
        Handover handover = handoverRepository.findById(shipmentId).orElse(null);
        if ("DELIVERED".equals(shipment.getCurrentStep())
                || (handover != null && "DELIVERED".equals(handover.getStatus()))) {
            throw new BadRequestException("Parcel already delivered.");
        }
        if (handover == null) {
            String step = shipment.getCurrentStep();
            if (!"IN_TRANSIT".equals(step) && !"ARRIVED".equals(step)) {
                throw new NotFoundException("Parcel not found.");
            }
            String createdStatus = "ARRIVED".equals(step) ? "READY_FOR_PICKUP" : "IN_TRANSIT";
            handover = handoverRepository.save(new Handover(shipmentId, createdStatus, pin(), Instant.now()));
        }
        if (!suppliedPin.isEmpty() && !handover.getRecipientPin().equals(suppliedPin)) {
            throw new BadRequestException("Invalid recipient PIN.");
        }
        String note = request.proofNote() == null ? null : request.proofNote().trim();
        if (note != null && note.isBlank()) {
            note = null;
        }
        if (note != null && note.length() > 200) {
            throw new BadRequestException("Proof note is too long.");
        }
        Instant now = Instant.now();
        handover.markDelivered(note, now);
        handover.assignHandedOverBy(principal.id());
        if (!"DELIVERED".equals(shipment.getCurrentStep())) {
            shipment.advanceTo("DELIVERED");
            UUID stepEventId = UUID.randomUUID();
            stepEventRepository.save(new StepEvent(stepEventId, shipment.getId(), "DELIVERED", now));
            eventPublisher.shipmentStepUpdated(new LogisticsEvents.ShipmentStepUpdated(
                    shipment.getId(),
                    shipment.getRequestId(),
                    shipment.getTrackingCode(),
                    "DELIVERED",
                    stepEventId
            ));
        }
        String sender = shipperNames.namesById(List.of(parcel.getShipperId()))
                .getOrDefault(parcel.getShipperId(), "—");
        return toView(
                handover,
                shipment,
                parcel,
                trip,
                sender,
                actorName(handover, accountLabels.labelsById(List.of(principal.id())))
        );
    }

    @Transactional
    public Optional<HandoverView> lookup(JwtPrincipal principal, String code) {
        requireAgency(principal);
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        String normalized = code.trim();
        List<HandoverView> rows = views(load(principal.id()));
        Optional<HandoverView> byTracking = rows.stream()
                .filter(row -> row.trackingCode().equalsIgnoreCase(normalized))
                .findFirst();
        if (byTracking.isPresent()) {
            return byTracking;
        }
        return rows.stream()
                .filter(row -> row.tripBarcode().equalsIgnoreCase(normalized))
                .findFirst();
    }

    private List<HandoverView> views(AgencyParcels parcels) {
        List<PaidParcel> candidates = parcels.handoverCandidates();
        Map<UUID, List<StepEvent>> events = eventsByShipment(candidates);
        Map<UUID, String> names = shipperNames.namesById(
                candidates.stream().map(row -> row.parcel().getShipperId()).distinct().toList()
        );
        List<PreparedHandover> prepared = new ArrayList<>();
        for (PaidParcel row : candidates) {
            prepared.add(new PreparedHandover(
                    ensure(row.shipment(), events),
                    row.shipment(),
                    row.parcel(),
                    row.trip(),
                    names.getOrDefault(row.parcel().getShipperId(), "—")
            ));
        }
        Map<UUID, String> actorLabels = accountLabels.labelsById(
                prepared.stream()
                        .map(row -> row.handover().getHandedOverBy())
                        .filter(id -> id != null)
                        .distinct()
                        .toList()
        );
        List<HandoverView> rows = new ArrayList<>();
        for (PreparedHandover row : prepared) {
            rows.add(toView(
                    row.handover(),
                    row.shipment(),
                    row.parcel(),
                    row.trip(),
                    row.sender(),
                    actorName(row.handover(), actorLabels)
            ));
        }
        return rows;
    }

    private Handover ensure(Shipment shipment, Map<UUID, List<StepEvent>> events) {
        Handover handover = handoverRepository.findById(shipment.getId()).orElseGet(() -> {
            Instant now = Instant.now();
            if ("DELIVERED".equals(shipment.getCurrentStep())) {
                Instant at = stepAt(events, shipment.getId(), "DELIVERED", now);
                Handover created = new Handover(shipment.getId(), "DELIVERED", pin(), at);
                created.markDelivered(null, at);
                return handoverRepository.save(created);
            }
            if (arrivedForPickup(shipment.getCurrentStep())) {
                Instant arrived = arrivalAt(events, shipment, now);
                return handoverRepository.save(new Handover(shipment.getId(), "READY_FOR_PICKUP", pin(), arrived));
            }
            return handoverRepository.save(new Handover(shipment.getId(), "IN_TRANSIT", pin(), null));
        });
        alignPickupStatus(handover, shipment, events);
        return handover;
    }

    /** Prêt pour retrait dès que la fiche colis est sur Arrivée (`IN_TRANSIT` ou `ARRIVED`). */
    private void alignPickupStatus(Handover handover, Shipment shipment, Map<UUID, List<StepEvent>> events) {
        String status = handover.getStatus();
        if ("DELIVERED".equals(status) || "DISPUTE".equals(status)) {
            return;
        }
        if ("DELIVERED".equals(shipment.getCurrentStep())) {
            handover.closeBecauseShipmentDelivered(stepAt(events, shipment.getId(), "DELIVERED", Instant.now()));
            return;
        }
        if (arrivedForPickup(shipment.getCurrentStep())) {
            handover.markReadyForPickup(arrivalAt(events, shipment, Instant.now()));
            return;
        }
        if (!"IN_TRANSIT".equals(status)) {
            handover.markInTransit();
        }
    }

    private AgencyParcels load(UUID agencyId) {
        List<Trip> trips = tripRepository.findByProviderIdOrderByFlightDateAsc(agencyId);
        if (trips.isEmpty()) {
            return new AgencyParcels(List.of());
        }
        Map<UUID, Trip> tripsById = trips.stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        List<ParcelRequest> requests = parcelRequestRepository.findByTripIdIn(tripsById.keySet());
        if (requests.isEmpty()) {
            return new AgencyParcels(List.of());
        }
        Map<UUID, ParcelRequest> requestsById = requests.stream()
                .collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        List<PaidParcel> paid = shipmentRepository.findByRequestIdInAndPaidTrue(requestsById.keySet()).stream()
                .map(shipment -> {
                    ParcelRequest parcel = requestsById.get(shipment.getRequestId());
                    if (parcel == null) {
                        return null;
                    }
                    Trip trip = tripsById.get(parcel.getTripId());
                    if (trip == null) {
                        return null;
                    }
                    return new PaidParcel(shipment, parcel, trip);
                })
                .filter(row -> row != null)
                .toList();
        return new AgencyParcels(paid);
    }

    private Map<UUID, List<StepEvent>> eventsByShipment(List<PaidParcel> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = rows.stream().map(row -> row.shipment().getId()).toList();
        Map<UUID, List<StepEvent>> grouped = new HashMap<>();
        for (StepEvent event : stepEventRepository.findByShipmentIdIn(ids)) {
            grouped.computeIfAbsent(event.getShipmentId(), ignored -> new ArrayList<>()).add(event);
        }
        return grouped;
    }

    /** L’étape Arrivée de la fiche colis est enregistrée `IN_TRANSIT`. Le scan voyageur enregistre `ARRIVED`. */
    private static boolean arrivedForPickup(String step) {
        return "IN_TRANSIT".equals(step) || "ARRIVED".equals(step);
    }

    private static boolean arrivedOrDelivered(String step) {
        return arrivedForPickup(step) || "DELIVERED".equals(step);
    }

    private static Instant arrivalAt(Map<UUID, List<StepEvent>> events, Shipment shipment, Instant fallback) {
        String step = "ARRIVED".equals(shipment.getCurrentStep()) ? "ARRIVED" : "IN_TRANSIT";
        return stepAt(events, shipment.getId(), step, fallback);
    }

    private static Instant stepAt(Map<UUID, List<StepEvent>> events, UUID shipmentId, String step, Instant fallback) {
        return events.getOrDefault(shipmentId, List.of()).stream()
                .filter(event -> step.equals(event.getStep()))
                .map(StepEvent::getConfirmedAt)
                .max(Comparator.naturalOrder())
                .orElse(fallback);
    }

    private String actorName(Handover handover, Map<UUID, String> actorLabels) {
        UUID actor = handover.getHandedOverBy();
        if (actor == null) {
            return "—";
        }
        String label = actorLabels.get(actor);
        return label == null || label.isBlank() ? "—" : label;
    }

    private HandoverView toView(
            Handover handover,
            Shipment shipment,
            ParcelRequest parcel,
            Trip trip,
            String sender,
            String handedOverByName
    ) {
        String traveler = "TRAVELER_DIRECT".equals(handover.getMode()) ? handedOverByName : "—";
        return new HandoverView(
                shipment.getId(),
                shipment.getId(),
                shipment.getTrackingCode(),
                trip.getTripCode().toString(),
                traveler,
                sender,
                "",
                trip.getDestinationCity(),
                "",
                parcel.getWeightKg().doubleValue(),
                parcel.getContent(),
                null,
                handover.getMode(),
                handover.getStatus(),
                proofLabel(handover),
                handover.getArrivedAt(),
                handover.getHandedOverAt(),
                "",
                handedOverByName
        );
    }

    private static String proofLabel(Handover handover) {
        if (handover.getProofNote() != null && !handover.getProofNote().isBlank()) {
            return handover.getProofNote();
        }
        if ("DELIVERED".equals(handover.getStatus())) {
            return "TRAVELER_DIRECT".equals(handover.getMode()) ? "Remis par le voyageur" : "Remis au bureau";
        }
        return null;
    }

    private static boolean agencyDeliveryBetween(HandoverView row, Instant start, Instant end) {
        return "AGENCY_OFFICE".equals(row.handoverMode())
                && "DELIVERED".equals(row.status())
                && row.handedOverAt() != null
                && !row.handedOverAt().isBefore(start)
                && row.handedOverAt().isBefore(end);
    }

    private String pin() {
        return String.format("%04d", random.nextInt(10_000));
    }

    /**
     * Même clôture que la confirmation agence : le colis passe à livré, le dossier de remise
     * est clos, et l’expéditeur est notifié. Le voyageur doit présenter le code destinataire.
     */
    @Transactional
    public void confirmForTraveler(JwtPrincipal principal, ConfirmRequest request) {
        if (principal.role() != Role.TRAVELER) {
            throw new ForbiddenException("Traveler account required.");
        }
        if (request == null || request.parcelId() == null || request.parcelId().isBlank()) {
            throw new BadRequestException("Parcel not found.");
        }
        String suppliedPin = request.recipientPin() == null ? "" : request.recipientPin().trim();
        if (suppliedPin.isEmpty()) {
            throw new BadRequestException("Invalid recipient PIN.");
        }
        Shipment shipment = resolveTravelerShipment(request.parcelId().trim());
        if (!shipment.isPaid()) {
            throw new NotFoundException("Parcel not found.");
        }
        Handover handover = handoverRepository.findById(shipment.getId()).orElse(null);
        if ("DELIVERED".equals(shipment.getCurrentStep())
                || (handover != null && "DELIVERED".equals(handover.getStatus()))) {
            throw new BadRequestException("Parcel already delivered.");
        }
        if (handover == null) {
            throw new NotFoundException("Parcel not found.");
        }
        if (!handover.getRecipientPin().equals(suppliedPin)) {
            throw new BadRequestException("Invalid recipient PIN.");
        }
        String note = request.proofNote() == null ? null : request.proofNote().trim();
        if (note != null && note.isBlank()) {
            note = null;
        }
        if (note != null && note.length() > 200) {
            throw new BadRequestException("Proof note is too long.");
        }
        Instant now = Instant.now();
        handover.markDeliveredByTraveler(note, now);
        handover.assignHandedOverBy(principal.id());
        if (!"DELIVERED".equals(shipment.getCurrentStep())) {
            shipment.advanceTo("DELIVERED");
            UUID stepEventId = UUID.randomUUID();
            stepEventRepository.save(new StepEvent(stepEventId, shipment.getId(), "DELIVERED", now));
            eventPublisher.shipmentStepUpdated(new LogisticsEvents.ShipmentStepUpdated(
                    shipment.getId(),
                    shipment.getRequestId(),
                    shipment.getTrackingCode(),
                    "DELIVERED",
                    stepEventId
            ));
        }
    }

    private Shipment resolveTravelerShipment(String raw) {
        UUID parsed = parseUuid(raw);
        if (parsed != null) {
            Optional<Shipment> byId = shipmentRepository.findById(parsed);
            if (byId.isPresent()) {
                return byId.get();
            }
        }
        Optional<Shipment> byCode = shipmentRepository.findByTrackingCodeIgnoreCase(raw);
        if (byCode.isPresent()) {
            return byCode.get();
        }
        String hex = raw.replaceFirst("(?i)^pkg_?", "").replace("-", "");
        if (hex.matches("(?i)[0-9a-f]{6,}")) {
            List<Shipment> matches = shipmentRepository.findByTrackingCodeStartingWithIgnoreCase("PKG_" + hex);
            if (matches.size() > 1) {
                throw new BadRequestException("Several parcels match these characters. Enter more of the code.");
            }
            if (matches.size() == 1) {
                return matches.get(0);
            }
        }
        throw new NotFoundException("Parcel not found.");
    }

    private static UUID parseUuid(String value) {
        String compact = value.replace("-", "");
        if (compact.length() != 32 || !compact.matches("(?i)[0-9a-f]+")) {
            return null;
        }
        try {
            return UUID.fromString(
                    compact.substring(0, 8) + "-"
                            + compact.substring(8, 12) + "-"
                            + compact.substring(12, 16) + "-"
                            + compact.substring(16, 20) + "-"
                            + compact.substring(20)
            );
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static void requireAgency(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER || principal.kind() != ProviderKind.AGENCY) {
            throw new ForbiddenException("Agency account required.");
        }
    }

    private record PaidParcel(Shipment shipment, ParcelRequest parcel, Trip trip) {
    }

    private record PreparedHandover(
            Handover handover,
            Shipment shipment,
            ParcelRequest parcel,
            Trip trip,
            String sender
    ) {
    }

    private record AgencyParcels(List<PaidParcel> paid) {
        private List<PaidParcel> handoverCandidates() {
            return paid.stream()
                    .filter(row -> {
                        String step = row.shipment().getCurrentStep();
                        return "IN_TRANSIT".equals(step)
                                || "ARRIVED".equals(step)
                                || "DELIVERED".equals(step);
                    })
                    .toList();
        }
    }

    public record HandoverView(
            UUID id,
            UUID parcelId,
            String trackingCode,
            String tripBarcode,
            String travelerName,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            double declaredWeightKg,
            String declaredContents,
            String departurePhotoUrl,
            String handoverMode,
            String status,
            String proofLabel,
            Instant arrivedAt,
            Instant handedOverAt,
            String expectedRecipientPin,
            String handedOverByName
    ) {
    }

    public record HandoverStats(
            long inTransit,
            long arrivedToHandover,
            long agencyHandoversToday,
            long agencyHandoversMonth,
            long travelerHandoversSynced
    ) {
    }

    public record ConfirmRequest(String parcelId, String recipientPin, String proofNote) {
    }
}
