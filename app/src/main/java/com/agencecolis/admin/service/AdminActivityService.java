package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.domain.JournalEntry;
import com.agencecolis.admin.repo.JournalEntryRepository;
import com.agencecolis.admin.web.dto.AdminAuditResponse;
import com.agencecolis.admin.web.dto.AdminRequestResponse;
import com.agencecolis.admin.web.dto.AdminShipmentResponse;
import com.agencecolis.admin.web.dto.AdminTripResponse;
import com.agencecolis.identity.ShipperNames;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.search.DisputeReferenceQuery;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.ProviderNames;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminActivityService {

    private final TripRepository tripRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final ProviderNames providerNames;
    private final ProfileRepository profileRepository;
    private final ShipperNames shipperNames;
    private final JournalEntryRepository journalEntryRepository;
    private final AdminJournal adminJournal;
    private final AdminAccess adminAccess;
    @Transactional(readOnly = true)
    public List<AdminTripResponse> listTrips(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.TRIPS_READ);
        List<Trip> trips = tripRepository.findAll();
        if (trips.isEmpty()) {
            return List.of();
        }
        List<UUID> providerIds = trips.stream().map(Trip::getProviderId).distinct().toList();
        Map<UUID, String> agencies = providerNames.namesByUserId(providerIds);
        Map<UUID, UUID> profileIds = profileRepository.findByUserIdIn(providerIds).stream()
                .collect(Collectors.toMap(Profile::getUserId, Profile::getId, (left, right) -> left));
        return trips.stream()
                .map(trip -> toTrip(trip, agencies.getOrDefault(trip.getProviderId(), ""), profileIds.get(trip.getProviderId())))
                .sorted(Comparator.comparing(AdminTripResponse::departsOn).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminTripResponse getTrip(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.TRIPS_READ);
        Trip trip = tripRepository.findById(id).orElseThrow(() -> new NotFoundException("Trip not found."));
        Map<UUID, String> agencies = providerNames.namesByUserId(List.of(trip.getProviderId()));
        UUID profileId = profileRepository.findByUserId(trip.getProviderId()).map(Profile::getId).orElse(null);
        return toTrip(trip, agencies.getOrDefault(trip.getProviderId(), ""), profileId);
    }

    @Transactional
    public AdminTripResponse withdrawTrip(JwtPrincipal principal, UUID id, String reason) {
        adminAccess.requireSuperAdmin(principal);
        String motif = reason == null ? "" : reason.trim();
        if (motif.isBlank()) {
            throw new BadRequestException("Withdrawal reason is required.");
        }
        Trip trip = tripRepository.findById(id).orElseThrow(() -> new NotFoundException("Trip not found."));
        if (!"closed".equalsIgnoreCase(trip.getStatus())) {
            if (!"published".equalsIgnoreCase(trip.getStatus()) && !"paused".equalsIgnoreCase(trip.getStatus())) {
                throw new BadRequestException("Only published or paused trips can be withdrawn.");
            }
            trip.close();
        }
        String label = route(trip) + " — " + motif;
        if (label.length() > 240) {
            label = label.substring(0, 240);
        }
        adminJournal.record(principal, "trip_withdrawn", label, "/trips/" + trip.getId());
        Map<UUID, String> agencies = providerNames.namesByUserId(List.of(trip.getProviderId()));
        UUID profileId = profileRepository.findByUserId(trip.getProviderId()).map(Profile::getId).orElse(null);
        return toTrip(trip, agencies.getOrDefault(trip.getProviderId(), ""), profileId);
    }

    @Transactional(readOnly = true)
    public List<AdminRequestResponse> listRequests(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.REQUESTS_READ);
        return assembleRequests(parcelRequestRepository.findAll());
    }

    @Transactional(readOnly = true)
    public AdminRequestResponse getRequest(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.REQUESTS_READ);
        ParcelRequest request = parcelRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        return assembleRequests(List.of(request)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<AdminShipmentResponse> listShipments(JwtPrincipal principal, String reference) {
        adminAccess.require(principal, AdminPermission.SHIPMENTS_READ);
        String raw = reference == null ? "" : reference.trim();
        if (raw.isEmpty()) {
            return assembleShipments(shipmentRepository.findAll());
        }
        DisputeReferenceQuery ref = DisputeReferenceQuery.parse(raw);
        if (ref.tooShortToSearch()) {
            return List.of();
        }
        String needle = ref.hexNeedle().length() >= ref.minHexFragment() ? ref.hexNeedle() : ref.trackingNeedle();
        return assembleShipments(shipmentRepository.findByTrackingCodeIgnoreCaseContaining(needle));
    }

    @Transactional(readOnly = true)
    public AdminShipmentResponse getShipmentByReference(JwtPrincipal principal, String reference) {
        adminAccess.require(principal, AdminPermission.SHIPMENTS_READ);
        Shipment shipment = shipmentRepository.findByTrackingCodeIgnoreCase(reference)
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        return assembleShipments(List.of(shipment)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<AdminAuditResponse> listAudit(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.AUDIT_READ);
        return journalEntryRepository.findAllByOrderByOccurredAtDesc().stream()
                .map(this::toAudit)
                .toList();
    }

    private List<AdminRequestResponse> assembleRequests(List<ParcelRequest> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<UUID, Trip> trips = tripRepository.findAllById(
                requests.stream().map(ParcelRequest::getTripId).distinct().toList()
        ).stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        Map<UUID, String> names = shipperNames.namesById(
                requests.stream().map(ParcelRequest::getShipperId).distinct().toList()
        );
        return requests.stream()
                .map(request -> {
                    Trip trip = trips.get(request.getTripId());
                    String route = trip == null ? "" : route(trip);
                    return new AdminRequestResponse(
                            request.getId(),
                            request.getTripId(),
                            request.getShipperId(),
                            route,
                            names.getOrDefault(request.getShipperId(), ""),
                            request.getWeightKg(),
                            request.getNote(),
                            request.getStatus(),
                            request.getAmountCents(),
                            request.getPricePerKgCents(),
                            request.getCreatedAt()
                    );
                })
                .sorted(Comparator.comparing(AdminRequestResponse::sentAt).reversed())
                .toList();
    }

    private List<AdminShipmentResponse> assembleShipments(List<Shipment> shipments) {
        if (shipments.isEmpty()) {
            return List.of();
        }
        List<UUID> requestIds = shipments.stream().map(Shipment::getRequestId).toList();
        Map<UUID, ParcelRequest> requests = parcelRequestRepository.findAllById(requestIds).stream()
                .collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        Map<UUID, Trip> trips = tripRepository.findAllById(
                requests.values().stream().map(ParcelRequest::getTripId).distinct().toList()
        ).stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        Map<UUID, String> agencies = providerNames.namesByUserId(
                trips.values().stream().map(Trip::getProviderId).distinct().toList()
        );
        Map<UUID, String> shippers = shipperNames.namesById(
                requests.values().stream().map(ParcelRequest::getShipperId).distinct().toList()
        );
        Map<UUID, LocalDate> latestOn = latestDates(shipments, requests);

        return shipments.stream()
                .map(shipment -> {
                    ParcelRequest request = requests.get(shipment.getRequestId());
                    if (request == null) {
                        return null;
                    }
                    Trip trip = trips.get(request.getTripId());
                    String route = trip == null ? "" : route(trip);
                    String agency = trip == null ? "" : agencies.getOrDefault(trip.getProviderId(), "");
                    return new AdminShipmentResponse(
                            shipment.getId(),
                            shipment.getTrackingCode(),
                            route,
                            agency,
                            latestOn.get(shipment.getId()),
                            uiStep(shipment.getCurrentStep()),
                            shipment.isPaid(),
                            request.getShipperId(),
                            shippers.getOrDefault(request.getShipperId(), "")
                    );
                })
                .filter(row -> row != null)
                .sorted(Comparator.comparing(
                        AdminShipmentResponse::on,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    private Map<UUID, LocalDate> latestDates(List<Shipment> shipments, Map<UUID, ParcelRequest> requests) {
        List<UUID> shipmentIds = shipments.stream().map(Shipment::getId).toList();
        Map<UUID, LocalDate> result = new HashMap<>();
        if (!shipmentIds.isEmpty()) {
            for (StepEvent event : stepEventRepository.findByShipmentIdIn(shipmentIds)) {
                LocalDate day = event.getConfirmedAt().atZone(ZoneOffset.UTC).toLocalDate();
                result.merge(event.getShipmentId(), day, (left, right) -> left.isAfter(right) ? left : right);
            }
        }
        for (Shipment shipment : shipments) {
            result.computeIfAbsent(shipment.getId(), id -> {
                ParcelRequest request = requests.get(shipment.getRequestId());
                if (request == null || request.getCreatedAt() == null) {
                    return null;
                }
                return request.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            });
        }
        return result;
    }

    private AdminTripResponse toTrip(Trip trip, String agency, UUID providerProfileId) {
        return new AdminTripResponse(
                trip.getId(),
                trip.getProviderId(),
                providerProfileId,
                agency,
                trip.getDepartureCity(),
                trip.getDestinationCity(),
                trip.getFlightDate(),
                trip.getPricePerKgCents(),
                trip.getRemainingKg(),
                trip.getDepositAddress(),
                List.copyOf(trip.getParcelTypes()),
                trip.getStatus()
        );
    }

    private AdminAuditResponse toAudit(JournalEntry entry) {
        LocalDate on = entry.getOccurredAt().atZone(ZoneOffset.UTC).toLocalDate();
        return new AdminAuditResponse(
                entry.getId(),
                entry.getOperatorLabel(),
                entry.getAction(),
                entry.getTargetLabel(),
                entry.getTargetPath(),
                on
        );
    }

    private static String route(Trip trip) {
        return trip.getDepartureCity() + " → " + trip.getDestinationCity();
    }

    private static String uiStep(String raw) {
        if (raw == null) {
            return "deposit";
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "IN_TRANSIT", "TRANSIT" -> "transit";
            case "ARRIVED", "ARRIVAL" -> "arrival";
            case "DELIVERED" -> "delivered";
            default -> "deposit";
        };
    }

}