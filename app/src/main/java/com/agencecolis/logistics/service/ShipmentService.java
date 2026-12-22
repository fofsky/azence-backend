package com.agencecolis.logistics.service;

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
import com.agencecolis.logistics.web.dto.ShipmentResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.LogisticsEvents;
import com.agencecolis.platform.search.DisputeReferenceQuery;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.agencecolis.logistics.web.dto.ShipmentSummaryResponse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShipmentService {

    private static final Map<String, String> NEXT_STEP = Map.of(
            "CREATED", "DEPOSITED",
            "DEPOSITED", "IN_TRANSIT",
            "IN_TRANSIT", "DELIVERED",
            "ARRIVED", "DELIVERED"
    );

    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final LogisticsEventPublisher eventPublisher;
    private final RecipientPickupPinService recipientPickupPinService;
    private final HandoverRepository handoverRepository;
    private final TripCapacityPauser tripCapacityPauser;

    @Transactional(readOnly = true)
    public List<ShipmentSummaryResponse> listPaidForProvider(JwtPrincipal principal, String reference) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
        List<Trip> trips = tripRepository.findByProviderIdOrderByFlightDateAsc(principal.id());
        if (trips.isEmpty()) {
            return List.of();
        }
        Map<UUID, Trip> tripsById = trips.stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        List<ParcelRequest> requests = parcelRequestRepository.findByTripIdIn(tripsById.keySet());
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<UUID, ParcelRequest> requestsById = requests.stream()
                .collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        DisputeReferenceQuery ref = DisputeReferenceQuery.parse(reference);
        return shipmentRepository.findByRequestIdInAndPaidTrue(requestsById.keySet()).stream()
                .filter(shipment -> ref.matchesTrackingCode(shipment.getTrackingCode()))
                .map(shipment -> toSummary(shipment, requestsById.get(shipment.getRequestId()), tripsById, false))
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional
    public List<ShipmentSummaryResponse> listForShipper(JwtPrincipal principal, String reference) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
        List<ParcelRequest> requests = parcelRequestRepository.findByShipperId(principal.id());
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<UUID, ParcelRequest> requestsById = requests.stream()
                .collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        Map<UUID, Trip> tripsById = tripRepository.findAllById(
                requests.stream().map(ParcelRequest::getTripId).distinct().toList()
        ).stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        DisputeReferenceQuery ref = DisputeReferenceQuery.parse(reference);
        return shipmentRepository.findByRequestIdInAndPaidTrue(requestsById.keySet()).stream()
                .filter(shipment -> ref.matchesTrackingCode(shipment.getTrackingCode()))
                .map(shipment -> toSummary(shipment, requestsById.get(shipment.getRequestId()), tripsById, true))
                .filter(Objects::nonNull)
                .toList();
    }

    private ShipmentSummaryResponse toSummary(
            Shipment shipment,
            ParcelRequest request,
            Map<UUID, Trip> tripsById,
            boolean includeRecipientPickupPin
    ) {
        if (request == null) {
            return null;
        }
        Trip trip = tripsById.get(request.getTripId());
        if (trip == null) {
            return null;
        }
        return new ShipmentSummaryResponse(
                shipment.getId(),
                shipment.getRequestId(),
                trip.getId(),
                trip.getDepartureCity(),
                trip.getDestinationCity(),
                shipment.getTrackingCode(),
                shipment.isPaid(),
                shipment.getCurrentStep(),
                request.getContent(),
                request.getWeightKg(),
                request.getAmountCents(),
                trip.getFlightDate(),
                trip.getProviderId(),
                trip.getDepositAddress(),
                pickupPinForSummary(shipment, request, includeRecipientPickupPin)
        );
    }

    private String pickupPinForSummary(
            Shipment shipment,
            ParcelRequest request,
            boolean includeRecipientPickupPin
    ) {
        if (!includeRecipientPickupPin || !shipment.isPaid() || !request.isWeightConfirmed()) {
            return null;
        }
        return handoverRepository.findById(shipment.getId())
                .map(Handover::getRecipientPin)
                .orElseGet(() -> recipientPickupPinService.ensureForShipment(shipment.getId()));
    }

    @Transactional(readOnly = true)
    public ShipmentResponse get(JwtPrincipal principal, UUID id) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        assertCanView(principal, shipment);
        return toResponse(shipment, principal.role() == Role.SHIPPER);
    }

    @Transactional
    public ShipmentResponse advance(JwtPrincipal principal, UUID id) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        ParcelRequest request = parcelRequestRepository.findById(shipment.getRequestId())
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can advance shipment steps.");
        }
        String next = NEXT_STEP.get(shipment.getCurrentStep());
        if (next == null) {
            throw new BadRequestException("Shipment has no further steps.");
        }
        shipment.advanceTo(next);
        UUID stepEventId = UUID.randomUUID();
        stepEventRepository.save(new StepEvent(stepEventId, shipment.getId(), next, Instant.now()));
        eventPublisher.shipmentStepUpdated(new LogisticsEvents.ShipmentStepUpdated(
                shipment.getId(),
                shipment.getRequestId(),
                shipment.getTrackingCode(),
                next,
                stepEventId
        ));
        return toResponse(shipment, false);
    }

    @Transactional
    public List<ShipmentResponse> advanceByTripCode(JwtPrincipal principal, UUID tripCode) {
        Trip trip = tripRepository.findByTripCode(tripCode)
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (principal.role() != Role.PROVIDER || !trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("Only the trip provider can advance shipment steps.");
        }
        List<ParcelRequest> requests = parcelRequestRepository.findByTripIdIn(List.of(trip.getId()));
        if (requests.isEmpty()) {
            return List.of();
        }
        List<Shipment> shipments = shipmentRepository.findByRequestIdIn(
                requests.stream().map(ParcelRequest::getId).toList()
        );
        List<ShipmentResponse> advanced = new ArrayList<>();
        for (Shipment shipment : shipments) {
            String next = NEXT_STEP.get(shipment.getCurrentStep());
            if (next == null) {
                continue;
            }
            shipment.advanceTo(next);
            UUID stepEventId = UUID.randomUUID();
            stepEventRepository.save(new StepEvent(stepEventId, shipment.getId(), next, Instant.now()));
            eventPublisher.shipmentStepUpdated(new LogisticsEvents.ShipmentStepUpdated(
                    shipment.getId(),
                    shipment.getRequestId(),
                    shipment.getTrackingCode(),
                    next,
                    stepEventId
            ));
            advanced.add(toResponse(shipment, false));
        }
        return advanced;
    }

    @Transactional
    public String markPaidForRequest(UUID requestId) {
        ParcelRequest request = parcelRequestRepository.findById(requestId).orElse(null);
        if (request == null || !request.isWeightConfirmed()) {
            return null;
        }
        return shipmentRepository.findByRequestId(requestId).map(shipment -> {
            boolean alreadyPaid = shipment.isPaid();
            shipment.markPaid();
            if (!alreadyPaid) {
                tripRepository.findById(request.getTripId())
                        .ifPresent(trip -> trip.reserveKg(request.getWeightKg()));
            }
            tripCapacityPauser.pauseTripIfFilled(request.getTripId());
            return recipientPickupPinService.ensureForShipment(shipment.getId());
        }).orElse(null);
    }

    private void assertCanView(JwtPrincipal principal, Shipment shipment) {
        ParcelRequest request = parcelRequestRepository.findById(shipment.getRequestId())
                .orElseThrow(() -> new NotFoundException("Request not found."));
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        boolean shipper = principal.role() == Role.SHIPPER && request.getShipperId().equals(principal.id());
        boolean provider = principal.role() == Role.PROVIDER && trip.getProviderId().equals(principal.id());
        if (!shipper && !provider) {
            throw new ForbiddenException("Access denied for this shipment.");
        }
    }

    private ShipmentResponse toResponse(Shipment shipment, boolean includeRecipientPickupPin) {
        List<ShipmentResponse.StepEventResponse> steps = stepEventRepository
                .findByShipmentIdOrderByConfirmedAtAsc(shipment.getId())
                .stream()
                .map(e -> new ShipmentResponse.StepEventResponse(e.getId(), e.getStep(), e.getConfirmedAt()))
                .toList();
        ParcelRequest request = parcelRequestRepository.findById(shipment.getRequestId()).orElse(null);
        String pickupPin = request == null
                ? null
                : pickupPinForSummary(shipment, request, includeRecipientPickupPin);
        return new ShipmentResponse(
                shipment.getId(),
                shipment.getRequestId(),
                shipment.getTrackingCode(),
                shipment.isPaid(),
                shipment.getCurrentStep(),
                steps,
                pickupPin
        );
    }
}
