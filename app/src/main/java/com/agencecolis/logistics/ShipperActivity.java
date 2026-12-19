package com.agencecolis.logistics;

import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ShipperActivity {

    private final ParcelRequestRepository requestRepository;
    private final ShipmentRepository shipmentRepository;
    private final StepEventRepository stepEventRepository;
    private final TripRepository tripRepository;

    @Transactional(readOnly = true)
    public Map<UUID, Activity> forShippers(Collection<UUID> shipperIds) {
        if (shipperIds == null || shipperIds.isEmpty()) {
            return Map.of();
        }
        List<ParcelRequest> requests = requestRepository.findByShipperIdIn(shipperIds);
        Map<UUID, Trip> trips = tripRepository.findAllById(requests.stream().map(ParcelRequest::getTripId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Trip::getId, trip -> trip));
        List<UUID> requestIds = requests.stream().map(ParcelRequest::getId).toList();
        Map<UUID, Shipment> shipments = requestIds.isEmpty()
                ? Map.of()
                : shipmentRepository.findByRequestIdIn(requestIds).stream()
                .collect(Collectors.toMap(Shipment::getRequestId, shipment -> shipment, (left, right) -> left));
        Map<UUID, Instant> latestStep = new HashMap<>();
        if (!shipments.isEmpty()) {
            for (StepEvent event : stepEventRepository.findByShipmentIdIn(shipments.values().stream().map(Shipment::getId).toList())) {
                latestStep.merge(event.getShipmentId(), event.getConfirmedAt(), (left, right) -> left.isAfter(right) ? left : right);
            }
        }

        Map<UUID, List<Parcel>> parcels = new HashMap<>();
        Map<UUID, Long> counts = new HashMap<>();
        for (UUID shipperId : shipperIds) {
            counts.put(shipperId, 0L);
            parcels.put(shipperId, new ArrayList<>());
        }
        for (ParcelRequest request : requests) {
            counts.merge(request.getShipperId(), 1L, Long::sum);
            Shipment shipment = shipments.get(request.getId());
            if (shipment == null) {
                continue;
            }
            Trip trip = trips.get(request.getTripId());
            Instant when = latestStep.getOrDefault(shipment.getId(), request.getCreatedAt());
            parcels.computeIfAbsent(request.getShipperId(), key -> new ArrayList<>()).add(new Parcel(
                    shipment.getTrackingCode(),
                    route(trip),
                    trip == null ? null : trip.getProviderId(),
                    when == null ? null : when.atZone(ZoneOffset.UTC).toLocalDate(),
                    step(shipment.getCurrentStep()),
                    shipment.isPaid()
            ));
        }
        Map<UUID, Activity> result = new HashMap<>();
        for (UUID shipperId : shipperIds) {
            List<Parcel> rows = parcels.getOrDefault(shipperId, List.of());
            rows.sort(Comparator.comparing(Parcel::on, Comparator.nullsLast(Comparator.reverseOrder())));
            result.put(shipperId, new Activity(counts.getOrDefault(shipperId, 0L), rows));
        }
        return result;
    }

    private static String route(Trip trip) {
        if (trip == null) {
            return "";
        }
        return trip.getDepartureCity() + " → " + trip.getDestinationCity();
    }

    private static String step(String raw) {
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

    public record Parcel(
            String reference,
            String route,
            UUID providerId,
            LocalDate on,
            String step,
            boolean paid
    ) {
    }

    public record Activity(long requestCount, List<Parcel> parcels) {
    }
}
