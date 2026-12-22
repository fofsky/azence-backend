package com.agencecolis.logistics.service;

import com.agencecolis.identity.ShipperNames;
import com.agencecolis.logistics.domain.City;
import com.agencecolis.logistics.domain.Handover;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.messaging.LogisticsEventPublisher;
import com.agencecolis.logistics.repo.CityRepository;
import com.agencecolis.logistics.repo.HandoverRepository;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.messaging.LogisticsEvents;
import com.agencecolis.logistics.web.dto.TripResponse;
import com.agencecolis.payments.service.ConnectService;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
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
public class TripService {

    private final TripRepository tripRepository;
    private final CityRepository cityRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final LogisticsEventPublisher eventPublisher;
    private final HandoverRepository handoverRepository;
    private final RecipientPickupPinService recipientPickupPinService;
    private final ShipperNames shipperNames;
    private final TripDepartureCloser tripDepartureCloser;
    private final TripCapacityPauser tripCapacityPauser;
    private final ProfileRepository profileRepository;
    private final ShipperBlockService shipperBlockService;
    private final ConnectService connectService;

    @Transactional
    public TripResponse create(
            JwtPrincipal principal,
            String departureCity,
            String destinationCity,
            LocalDate flightDate,
            long pricePerKgCents,
            double totalKg,
            String depositAddress,
            List<String> parcelTypes
    ) {
        requireProvider(principal);
        if (flightDate.isBefore(LocalDate.now())) {
            throw new BadRequestException("Flight date must be today or later.");
        }
        City departure = requireCity(departureCity);
        City destination = requireCity(destinationCity);
        Trip trip = tripRepository.save(new Trip(
                UUID.randomUUID(),
                principal.id(),
                departure.getName(),
                destination.getName(),
                flightDate,
                pricePerKgCents,
                BigDecimal.valueOf(totalKg).setScale(2, RoundingMode.HALF_UP),
                depositAddress.trim(),
                parcelTypes,
                false
        ));
        return toResponse(trip);
    }

    @Transactional
    public TripResponse publish(JwtPrincipal principal, UUID id) {
        Trip trip = requireOwnedTrip(principal, id);
        if (!"draft".equals(trip.getStatus()) && !"paused".equals(trip.getStatus())) {
            throw new BadRequestException("Only draft or paused trips can be published.");
        }
        requireActiveConnect(principal);
        trip.publish();
        if (!departsAfter24Hours(trip)) {
            trip.close();
        } else {
            tripCapacityPauser.pauseTripIfFilled(trip.getId());
        }
        return toResponse(trip);
    }

    private void requireActiveConnect(JwtPrincipal principal) {
        try {
            var status = connectService.status(principal);
            if (status == null || !"active".equalsIgnoreCase(status.status())) {
                throw new BadRequestException("Connect account must be active before publishing.");
            }
        } catch (NotFoundException ex) {
            throw new BadRequestException("Connect account must be active before publishing.");
        }
    }

    @Transactional
    public TripResponse pause(JwtPrincipal principal, UUID id) {
        Trip trip = requireOwnedTrip(principal, id);
        if (!"published".equals(trip.getStatus())) {
            throw new BadRequestException("Only published trips can be paused.");
        }
        trip.pause();
        return toResponse(trip);
    }

    @Transactional
    public TripResponse close(JwtPrincipal principal, UUID id) {
        Trip trip = requireOwnedTrip(principal, id);
        if ("closed".equals(trip.getStatus())) {
            throw new BadRequestException("Trip is already closed.");
        }
        trip.close();
        return toResponse(trip);
    }

    @Transactional
    public void delete(JwtPrincipal principal, UUID id) {
        Trip trip = requireOwnedTrip(principal, id);
        if (parcelRequestRepository.existsByTripId(id)) {
            throw new BadRequestException("This trip has requests and cannot be deleted.");
        }
        tripRepository.delete(trip);
    }

    @Transactional
    public TripResponse update(
            JwtPrincipal principal,
            UUID id,
            String departureCity,
            String destinationCity,
            LocalDate flightDate,
            long pricePerKgCents,
            double totalKg,
            String depositAddress,
            List<String> parcelTypes
    ) {
        Trip trip = requireOwnedTrip(principal, id);
        if (flightDate.isBefore(LocalDate.now()) && !flightDate.equals(trip.getFlightDate())) {
            throw new BadRequestException("Flight date must be today or later.");
        }
        City departure = requireCity(departureCity);
        City destination = requireCity(destinationCity);
        List<String> labels = new ArrayList<>();
        for (String label : parcelTypes == null ? List.<String>of() : parcelTypes) {
            String trimmed = label.trim();
            boolean duplicate = labels.stream().anyMatch(existing -> existing.equalsIgnoreCase(trimmed));
            if (duplicate) {
                throw new BadRequestException("Parcel types must be unique.");
            }
            labels.add(trimmed);
        }
        trip.revise(
                departure.getName(),
                destination.getName(),
                flightDate,
                pricePerKgCents,
                BigDecimal.valueOf(totalKg).setScale(2, RoundingMode.HALF_UP),
                depositAddress.trim(),
                labels
        );
        tripCapacityPauser.pauseTripIfFilled(trip.getId());
        return toResponse(trip);
    }

    @Transactional(readOnly = true)
    public List<TripResponse> listMine(JwtPrincipal principal) {
        requireProvider(principal);
        tripDepartureCloser.closeWithin24Hours();
        tripCapacityPauser.pauseFilledTrips();
        return tripRepository.findByProviderIdOrderByFlightDateAsc(principal.id()).stream()
                .map(TripService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TripResponse getMine(JwtPrincipal principal, UUID id) {
        tripCapacityPauser.pauseTripNow(id);
        return toResponse(requireOwnedTrip(principal, id));
    }

    @Transactional(readOnly = true)
    public List<TripResponse> feed(
            String departureCity,
            String destinationCity,
            Long maxPricePerKgCents,
            boolean verifiedOnly,
            UUID shipperViewerId
    ) {
        Set<UUID> hiddenProviders = new HashSet<>(profileRepository.findSuspendedUserIds());
        if (shipperViewerId != null) {
            hiddenProviders.addAll(shipperBlockService.blockedProviderUserIds(shipperViewerId));
        }
        Specification<Trip> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), "published"));
            predicates.add(cb.greaterThan(root.get("flightDate"), LocalDate.now().plusDays(1)));
            if (departureCity != null && !departureCity.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("departureCity")), departureCity.trim().toLowerCase(Locale.ROOT)));
            }
            if (destinationCity != null && !destinationCity.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("destinationCity")), destinationCity.trim().toLowerCase(Locale.ROOT)));
            }
            if (maxPricePerKgCents != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("pricePerKgCents"), maxPricePerKgCents));
            }
            if (verifiedOnly) {
                predicates.add(cb.isTrue(root.get("providerVerified")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        tripDepartureCloser.closeWithin24Hours();
        tripCapacityPauser.pauseFilledTrips();
        return tripRepository.findAll(spec).stream()
                .filter(trip -> !hiddenProviders.contains(trip.getProviderId()))
                .map(TripService::toResponse)
                .toList();
    }

    @Transactional
    public void markProviderVerified(UUID providerId, boolean verified) {
        tripRepository.updateVerifiedByProviderId(providerId, verified);
    }

    Trip requireOwnedTrip(JwtPrincipal principal, UUID id) {
        requireProvider(principal);
        Trip trip = tripRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        if (!trip.getProviderId().equals(principal.id())) {
            throw new ForbiddenException("You do not own this trip.");
        }
        return trip;
    }

    @Transactional(readOnly = true)
    public Trip findRegisteredByScan(JwtPrincipal principal, String code) {
        if (principal.role() != Role.TRAVELER) {
            throw new ForbiddenException("Traveler account required.");
        }
        return resolveScannedTrip(code)
                .orElseThrow(() -> new NotFoundException("This trip number is not registered."));
    }

    @Transactional
    public void markArrivedForTraveler(JwtPrincipal principal, String code) {
        Trip trip = findRegisteredByScan(principal, code);
        List<ParcelRequest> requests = parcelRequestRepository.findByTripIdIn(List.of(trip.getId()));
        if (requests.isEmpty()) {
            return;
        }
        List<Shipment> shipments = shipmentRepository.findByRequestIdIn(
                requests.stream().map(ParcelRequest::getId).toList()
        );
        Instant now = Instant.now();
        for (Shipment shipment : shipments) {
            String step = shipment.getCurrentStep();
            if ("DELIVERED".equals(step) || "ARRIVED".equals(step)) {
                continue;
            }
            shipment.advanceTo("ARRIVED");
            UUID stepEventId = UUID.randomUUID();
            stepEventRepository.save(new StepEvent(stepEventId, shipment.getId(), "ARRIVED", now));
            recipientPickupPinService.ensureForShipment(shipment.getId());
            handoverRepository.findById(shipment.getId()).ifPresent(handover -> handover.markReadyForPickup(now));
            eventPublisher.shipmentStepUpdated(new LogisticsEvents.ShipmentStepUpdated(
                    shipment.getId(),
                    shipment.getRequestId(),
                    shipment.getTrackingCode(),
                    "ARRIVED",
                    stepEventId
            ));
        }
    }

    @Transactional(readOnly = true)
    public List<TravelerScanParcel> parcelsForTrip(Trip trip) {
        List<ParcelRequest> requests = parcelRequestRepository.findByTripIdIn(List.of(trip.getId())).stream()
                .filter(request -> !"refused".equalsIgnoreCase(request.getStatus()))
                .sorted(Comparator.comparing(ParcelRequest::getCreatedAt))
                .toList();
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<UUID, Shipment> shipments = shipmentRepository.findByRequestIdIn(
                requests.stream().map(ParcelRequest::getId).toList()
        ).stream().collect(Collectors.toMap(Shipment::getRequestId, Function.identity(), (left, right) -> left));
        Map<UUID, String> names = shipperNames.namesById(
                requests.stream().map(ParcelRequest::getShipperId).distinct().toList()
        );
        List<TravelerScanParcel> parcels = new ArrayList<>();
        for (ParcelRequest request : requests) {
            Shipment shipment = shipments.get(request.getId());
            String code = shipment != null ? shipment.getTrackingCode() : request.getId().toString();
            String status = shipment != null && shipment.getCurrentStep() != null
                    ? shipment.getCurrentStep()
                    : request.getStatus();
            parcels.add(new TravelerScanParcel(
                    code,
                    request.getContent(),
                    request.getWeightKg().stripTrailingZeros().toPlainString(),
                    names.getOrDefault(request.getShipperId(), ""),
                    status,
                    pinHashFor(shipment)
            ));
        }
        return parcels;
    }

    public record TravelerScanParcel(
            String parcelCode,
            String content,
            String weightKg,
            String senderName,
            String status,
            String pinHash
    ) {
    }

    private String pinHashFor(Shipment shipment) {
        if (shipment == null) {
            return "";
        }
        return handoverRepository.findById(shipment.getId())
                .map(Handover::getRecipientPin)
                .filter(pin -> pin != null && !pin.isBlank())
                .map(TripService::sha256Hex)
                .orElse("");
    }

    private static String sha256Hex(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte part : hash) {
                builder.append(String.format("%02x", part));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Optional<Trip> resolveScannedTrip(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        String withoutPrefix = trimmed.replaceFirst("(?i)^TRIP-", "");
        for (String candidate : List.of(trimmed, withoutPrefix)) {
            UUID parsed = parseUuid(candidate);
            if (parsed == null) {
                continue;
            }
            Optional<Trip> byCode = tripRepository.findByTripCode(parsed);
            if (byCode.isPresent()) {
                return byCode;
            }
            Optional<Trip> byId = tripRepository.findById(parsed);
            if (byId.isPresent()) {
                return byId;
            }
        }
        if (trimmed.matches("(?i)^pkg_?[0-9a-f].*")) {
            return resolveByParcelPrefix(trimmed);
        }
        return resolveByTripPrefix(withoutPrefix);
    }

    private Optional<Trip> resolveByParcelPrefix(String raw) {
        String hex = raw.replaceFirst("(?i)^pkg_?", "").replace("-", "");
        if (!hex.matches("(?i)[0-9a-f]+")) {
            return Optional.empty();
        }
        if (hex.length() < 6) {
            throw new BadRequestException("Enter the first 6 characters of the parcel code.");
        }
        List<Shipment> matches = shipmentRepository.findByTrackingCodeStartingWithIgnoreCase("PKG_" + hex);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        if (matches.size() > 1) {
            throw new BadRequestException("Several parcels match these characters. Enter more of the code.");
        }
        return parcelRequestRepository.findById(matches.get(0).getRequestId())
                .flatMap(request -> tripRepository.findById(request.getTripId()));
    }

    private Optional<Trip> resolveByTripPrefix(String raw) {
        String hex = raw.replace("-", "");
        if (!hex.matches("(?i)[0-9a-f]+")) {
            return Optional.empty();
        }
        if (hex.length() < 6) {
            throw new BadRequestException("Enter the first 6 characters of the trip code.");
        }
        if (hex.length() >= 32) {
            return Optional.empty();
        }
        List<Trip> matches = tripRepository.findByTripCodePrefix(hex.toLowerCase(Locale.ROOT));
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        if (matches.size() > 1) {
            throw new BadRequestException("Several trips match these characters. Enter more of the code.");
        }
        return Optional.of(matches.get(0));
    }

    private static UUID parseUuid(String value) {
        String trimmed = value.trim();
        try {
            return UUID.fromString(trimmed);
        } catch (IllegalArgumentException ignored) {
            String hex = trimmed.replace("-", "");
            if (hex.length() != 32 || !hex.matches("(?i)[0-9a-f]{32}")) {
                return null;
            }
            String dashed = hex.replaceFirst(
                    "(?i)([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})",
                    "$1-$2-$3-$4-$5"
            );
            try {
                return UUID.fromString(dashed);
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
    }

    private City requireCity(String name) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("Choose a corridor city.");
        }
        City city = cityRepository.findByNameIgnoreCase(name.trim())
                .orElseThrow(() -> new BadRequestException("Choose a corridor city."));
        if (!city.isActive()) {
            throw new BadRequestException("Choose a corridor city.");
        }
        return city;
    }

    private static boolean departsAfter24Hours(Trip trip) {
        return trip.getFlightDate().isAfter(LocalDate.now().plusDays(1));
    }

    private static void requireProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
    }

    static TripResponse toResponse(Trip trip) {
        return new TripResponse(
                trip.getId(),
                trip.getProviderId(),
                trip.getDepartureCity(),
                trip.getDestinationCity(),
                trip.getFlightDate(),
                trip.getPricePerKgCents(),
                trip.getRemainingKg(),
                trip.getDepositAddress(),
                trip.getStatus(),
                trip.isProviderVerified(),
                List.copyOf(trip.getParcelTypes()),
                trip.getTripCode()
        );
    }
}
