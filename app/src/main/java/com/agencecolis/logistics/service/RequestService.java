package com.agencecolis.logistics.service;

import com.agencecolis.identity.ShipperNames;
import com.agencecolis.media.StoredFiles;
import com.agencecolis.logistics.RequestPaymentGate;
import com.agencecolis.logistics.RequestPaymentGate.ConfirmedRequestPayment;
import com.agencecolis.logistics.domain.Handover;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.messaging.LogisticsEventPublisher;
import com.agencecolis.notification.push.ShipperPushPublisher;
import com.agencecolis.logistics.repo.HandoverRepository;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.RequestContestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.logistics.web.dto.RequestResponse;
import com.agencecolis.platform.ids.ShipmentTrackingCodes;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.LogisticsEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RequestService implements RequestPaymentGate {

    private final TripRepository tripRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final RequestContestRepository requestContestRepository;
    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final LogisticsEventPublisher eventPublisher;
    private final ShipperPushPublisher shipperPushPublisher;
    private final ShipperNames shipperNames;
    private final HandoverRepository handoverRepository;
    private final RecipientPickupPinService recipientPickupPinService;
    private final TripCapacityPauser tripCapacityPauser;
    private final StoredFiles storedFiles;

    @Transactional
    public RequestResponse create(
            JwtPrincipal principal,
            UUID tripId,
            String content,
            double weightKg,
            String note,
            List<String> photoKeys
    ) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (!"published".equals(trip.getStatus()) || !trip.getFlightDate().isAfter(LocalDate.now().plusDays(1))) {
            throw new BadRequestException("Trip is not open for requests.");
        }
        BigDecimal weight = BigDecimal.valueOf(weightKg).setScale(2, RoundingMode.HALF_UP);
        if (bookableKg(trip, null).compareTo(weight) < 0) {
            throw new BadRequestException("Not enough remaining capacity on this trip.");
        }
        ParcelRequest request = parcelRequestRepository.save(new ParcelRequest(
                UUID.randomUUID(),
                trip.getId(),
                principal.id(),
                content.trim(),
                weight,
                note,
                trip.getPricePerKgCents(),
                photoKeys
        ));
        return response(request, trip, true);
    }

    @Transactional
    public List<RequestResponse> list(JwtPrincipal principal) {
        if (principal.role() == Role.SHIPPER) {
            return toResponses(parcelRequestRepository.findByShipperId(principal.id()), true);
        }
        if (principal.role() == Role.PROVIDER) {
            return listForProvider(principal);
        }
        throw new ForbiddenException("You cannot view these requests.");
    }

    @Transactional(readOnly = true)
    public List<RequestResponse> listForProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
        List<UUID> tripIds = tripRepository.findByProviderIdOrderByFlightDateAsc(principal.id()).stream()
                .map(Trip::getId)
                .toList();
        if (tripIds.isEmpty()) {
            return List.of();
        }
        return toResponses(parcelRequestRepository.findByTripIdIn(tripIds), false);
    }

    @Transactional(readOnly = true)
    public RequestResponse get(JwtPrincipal principal, UUID requestId) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        boolean owner = principal.role() == Role.SHIPPER && request.getShipperId().equals(principal.id());
        boolean provider = principal.role() == Role.PROVIDER && trip.getProviderId().equals(principal.id());
        if (!owner && !provider) {
            throw new ForbiddenException("Only the trip provider can view this request.");
        }
        return response(request, trip, owner);
    }

    @Transactional(readOnly = true)
    public List<RequestPhotoView> photos(JwtPrincipal principal, UUID requestId) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        boolean owner = principal.role() == Role.SHIPPER && request.getShipperId().equals(principal.id());
        boolean provider = principal.role() == Role.PROVIDER && trip.getProviderId().equals(principal.id());
        if (!owner && !provider) {
            throw new ForbiddenException("Only the trip provider can view this request.");
        }
        if (request.getPhotoKeys() == null || request.getPhotoKeys().isEmpty()) {
            return List.of();
        }
        return request.getPhotoKeys().stream()
                .map(RequestService::fileId)
                .flatMap(Optional::stream)
                .map(fileId -> storedFiles.completedUrl(fileId, request.getShipperId())
                        .map(url -> new RequestPhotoView(fileId, url)))
                .flatMap(Optional::stream)
                .toList();
    }

    private static Optional<UUID> fileId(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(key.trim()));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public record RequestPhotoView(UUID id, String url) {
    }

    @Transactional
    public RequestResponse accept(JwtPrincipal principal, UUID requestId) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can accept requests.");
        }
        if (!"pending".equals(request.getStatus())) {
            throw new BadRequestException("Request is not pending.");
        }
        if (!"published".equals(trip.getStatus())) {
            throw new BadRequestException("Trip is not published.");
        }
        if (bookableKg(trip, null).compareTo(request.getWeightKg()) < 0) {
            throw new BadRequestException("Not enough remaining capacity on this trip.");
        }

        long amountCents = amountCents(request.getPricePerKgCents(), request.getWeightKg());
        request.accept(amountCents);

        UUID shipmentId = UUID.randomUUID();
        Shipment shipment = shipmentRepository.save(new Shipment(
                shipmentId,
                request.getId(),
                ShipmentTrackingCodes.fromShipmentId(shipmentId)
        ));
        stepEventRepository.save(new StepEvent(UUID.randomUUID(), shipment.getId(), "CREATED", Instant.now()));

        eventPublisher.requestAccepted(new LogisticsEvents.RequestAccepted(
                request.getId(),
                trip.getId(),
                shipment.getId(),
                trip.getProviderId(),
                request.getShipperId(),
                amountCents
        ));
        return response(request, trip, false);
    }

    @Transactional
    public RequestResponse refuse(JwtPrincipal principal, UUID requestId, String reason) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can refuse requests.");
        }
        if (!"pending".equals(request.getStatus())) {
            throw new BadRequestException("Request is not pending.");
        }
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Refusal reason is required.");
        }
        request.refuse(reason.trim());
        shipperPushPublisher.notify(
                request.getShipperId(),
                "Demande refusée",
                "L'agence a refusé votre demande.",
                "/request/" + request.getId()
        );
        return response(request, trip, false);
    }

    @Transactional
    public RequestResponse update(
            JwtPrincipal principal,
            UUID requestId,
            String content,
            double weightKg,
            String note
    ) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can update this request.");
        }
        if (!"accepted".equals(request.getStatus())) {
            throw new BadRequestException("Request must be accepted before it can be updated.");
        }
        applyRevision(request, trip, content, weighedKg(weightKg), note, false);
        return response(request, trip, false);
    }

    @Transactional
    public RequestResponse confirmWeight(
            JwtPrincipal principal,
            UUID requestId,
            String content,
            double weightKg,
            String note
    ) {
        ParcelRequest request = loadForProvider(principal, requestId);
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        boolean alreadyConfirmed = request.isWeightConfirmed();
        BigDecimal weight = weighedKg(weightKg);
        applyRevision(request, trip, content, weight, note, true);
        if (!alreadyConfirmed) {
            shipperPushPublisher.notify(
                    request.getShipperId(),
                    "Poids confirmé",
                    "Vous pouvez passer au paiement.",
                    "/request/" + request.getId()
            );
        }
        return response(request, trip, false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConfirmedRequestPayment> findPayable(UUID requestId) {
        return parcelRequestRepository.findById(requestId)
                .filter(request -> "accepted".equals(request.getStatus()))
                .filter(ParcelRequest::isWeightConfirmed)
                .filter(request -> request.getAmountCents() != null)
                .map(request -> {
                    Trip trip = tripRepository.findById(request.getTripId())
                            .orElseThrow(() -> new NotFoundException("Trip not found."));
                    return new ConfirmedRequestPayment(trip.getProviderId(), request.getAmountCents());
                });
    }

    private ParcelRequest loadForProvider(JwtPrincipal principal, UUID requestId) {
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can update this request.");
        }
        if (!"accepted".equals(request.getStatus())) {
            throw new BadRequestException("Request must be accepted before it can be updated.");
        }
        return request;
    }

    private void applyRevision(
            ParcelRequest request,
            Trip trip,
            String content,
            BigDecimal weight,
            String note,
            boolean confirm
    ) {
        boolean paid = shipmentRepository.findByRequestId(request.getId()).map(Shipment::isPaid).orElse(false);
        if (confirm && paid) {
            throw new BadRequestException("Shipment is already paid.");
        }
        boolean weightChanged = weight.compareTo(request.getWeightKg()) != 0;
        if (weightChanged && paid) {
            BigDecimal available = trip.getRemainingKg().add(request.getWeightKg());
            if (available.compareTo(weight) < 0) {
                throw new BadRequestException("Not enough remaining capacity on this trip.");
            }
            trip.adjustReservedKg(request.getWeightKg(), weight);
        } else if (weightChanged && bookableKg(trip, request.getId()).compareTo(weight) < 0) {
            throw new BadRequestException("Not enough remaining capacity on this trip.");
        }
        if (!confirm && weightChanged && !paid && request.isWeightConfirmed()) {
            request.clearWeightConfirmation();
        }
        long pricePerKgCents = request.getPricePerKgCents();
        Long amount = paid ? null : amountCents(pricePerKgCents, weight);
        request.revise(content.trim(), weight, note == null ? "" : note.trim(), pricePerKgCents, amount);
        if (confirm) {
            request.confirmWeight(Instant.now());
        }
        if (paid) {
            tripCapacityPauser.pauseTripIfFilled(trip.getId());
        }
    }

    /**
     * Kilos still shown on the trip, minus accepted requests that are not paid yet.
     * Those requests do not change the stored kilos; payment does.
     */
    private BigDecimal bookableKg(Trip trip, UUID exceptRequestId) {
        List<ParcelRequest> accepted = parcelRequestRepository.findByTripIdIn(List.of(trip.getId())).stream()
                .filter(request -> "accepted".equals(request.getStatus()))
                .filter(request -> exceptRequestId == null || !request.getId().equals(exceptRequestId))
                .toList();
        if (accepted.isEmpty()) {
            return trip.getRemainingKg();
        }
        Set<UUID> paidIds = shipmentRepository.findByRequestIdInAndPaidTrue(
                accepted.stream().map(ParcelRequest::getId).toList()
        ).stream().map(Shipment::getRequestId).collect(Collectors.toSet());
        BigDecimal held = accepted.stream()
                .filter(request -> !paidIds.contains(request.getId()))
                .map(ParcelRequest::getWeightKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return trip.getRemainingKg().subtract(held);
    }

    private static BigDecimal weighedKg(double weightKg) {
        BigDecimal weight = BigDecimal.valueOf(weightKg).setScale(2, RoundingMode.HALF_UP);
        if (weight.signum() <= 0) {
            throw new BadRequestException("Weight must be greater than zero.");
        }
        return weight;
    }

    private static long amountCents(long pricePerKgCents, BigDecimal weightKg) {
        return BigDecimal.valueOf(pricePerKgCents)
                .multiply(weightKg)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    private List<RequestResponse> toResponses(List<ParcelRequest> requests, boolean includeRecipientPickupPin) {
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<UUID, Trip> trips = tripRepository.findAllById(
                requests.stream().map(ParcelRequest::getTripId).distinct().toList()
        ).stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        List<UUID> requestIds = requests.stream().map(ParcelRequest::getId).toList();
        Map<UUID, Shipment> shipments = shipmentRepository.findByRequestIdIn(requestIds).stream()
                .collect(Collectors.toMap(Shipment::getRequestId, Function.identity()));
        Map<UUID, Handover> handovers = pickupHandovers(shipments, includeRecipientPickupPin);
        Map<UUID, String> names = shipperNames.namesById(
                requests.stream().map(ParcelRequest::getShipperId).distinct().toList()
        );
        Map<UUID, UUID> contestByRequest = requestContestRepository.findByRequestIdIn(requestIds).stream()
                .collect(Collectors.toMap(
                        contest -> contest.getRequestId(),
                        contest -> contest.getId(),
                        (left, right) -> left
                ));
        return requests.stream()
                .map(request -> {
                    Trip trip = trips.get(request.getTripId());
                    if (trip == null) {
                        throw new NotFoundException("Trip not found.");
                    }
                    Shipment shipment = shipments.get(request.getId());
                    return toResponse(
                            request,
                            trip,
                            shipment,
                            names.getOrDefault(request.getShipperId(), ""),
                            resolvePickupPin(request, shipment, handovers, includeRecipientPickupPin),
                            contestByRequest.get(request.getId())
                    );
                })
                .toList();
    }

    private Map<UUID, Handover> pickupHandovers(Map<UUID, Shipment> shipments, boolean includeRecipientPickupPin) {
        if (!includeRecipientPickupPin || shipments.isEmpty()) {
            return Map.of();
        }
        List<UUID> shipmentIds = shipments.values().stream()
                .filter(Shipment::isPaid)
                .map(Shipment::getId)
                .toList();
        if (shipmentIds.isEmpty()) {
            return Map.of();
        }
        return handoverRepository.findAllById(shipmentIds).stream()
                .collect(Collectors.toMap(Handover::getShipmentId, Function.identity()));
    }

    private String resolvePickupPin(
            ParcelRequest request,
            Shipment shipment,
            Map<UUID, Handover> handovers,
            boolean includeRecipientPickupPin
    ) {
        if (!includeRecipientPickupPin || shipment == null || !shipment.isPaid() || !request.isWeightConfirmed()) {
            return null;
        }
        Handover handover = handovers.get(shipment.getId());
        if (handover != null) {
            return handover.getRecipientPin();
        }
        return recipientPickupPinService.ensureForShipment(shipment.getId());
    }

    private RequestResponse response(ParcelRequest request, Trip trip, boolean includeRecipientPickupPin) {
        Shipment shipment = shipmentRepository.findByRequestId(request.getId()).orElse(null);
        String name = shipperNames.namesById(List.of(request.getShipperId()))
                .getOrDefault(request.getShipperId(), "");
        Map<UUID, Handover> handovers = pickupHandovers(
                shipment == null ? Map.of() : Map.of(request.getId(), shipment),
                includeRecipientPickupPin
        );
        String pin = resolvePickupPin(request, shipment, handovers, includeRecipientPickupPin);
        UUID contestDisputeId = requestContestRepository.findByRequestId(request.getId()).map(contest -> contest.getId()).orElse(null);
        return toResponse(request, trip, shipment, name, pin, contestDisputeId);
    }

    private static RequestResponse toResponse(
            ParcelRequest request,
            Trip trip,
            Shipment shipment,
            String shipperName,
            String recipientPickupPin,
            UUID contestDisputeId
    ) {
        boolean paid = shipment != null && shipment.isPaid() && request.isWeightConfirmed();
        String pinForClient = paid ? recipientPickupPin : null;
        return new RequestResponse(
                request.getId(),
                request.getTripId(),
                request.getShipperId(),
                request.getContent(),
                request.getWeightKg(),
                request.getNote(),
                request.getPricePerKgCents(),
                request.getAmountCents(),
                request.getStatus(),
                request.isWeightConfirmed(),
                paid,
                List.copyOf(request.getPhotoKeys()),
                trip.getProviderId(),
                trip.getDepartureCity(),
                trip.getDestinationCity(),
                trip.getFlightDate(),
                shipperName,
                shipment == null ? null : shipment.getTrackingCode(),
                trip.getTripCode(),
                pinForClient,
                blankToNull(request.getRefusalReason()),
                contestDisputeId
        );
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
