package com.agencecolis.logistics.service;

import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TripCapacityPauser {

    private final TripRepository tripRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;

    @Scheduled(fixedDelay = 900_000)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void pauseFilledTrips() {
        pauseFilled(tripRepository.findByStatus("published"));
    }

    /**
     * Joins the caller's transaction so a payment or a paid-weight change is visible
     * before the kilos are compared.
     */
    @Transactional
    public void pauseTripIfFilled(UUID tripId) {
        tripRepository.findById(tripId).ifPresent(trip -> pauseFilled(List.of(trip)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void pauseTripNow(UUID tripId) {
        tripRepository.findById(tripId).ifPresent(trip -> pauseFilled(List.of(trip)));
    }

    private void pauseFilled(List<Trip> trips) {
        List<Trip> published = trips.stream()
                .filter(trip -> "published".equals(trip.getStatus()))
                .toList();
        if (published.isEmpty()) {
            return;
        }
        for (UUID tripId : filledByPaidWeight(published)) {
            published.stream()
                    .filter(trip -> trip.getId().equals(tripId))
                    .findFirst()
                    .ifPresent(Trip::pause);
        }
    }

    /**
     * Stored kilos drop only when a request is paid, so the kilos that were available
     * are the leftover plus the paid weights. The trip pauses when those paid weights
     * reach that quantity.
     */
    private Set<UUID> filledByPaidWeight(List<Trip> trips) {
        List<UUID> tripIds = trips.stream().map(Trip::getId).toList();
        List<ParcelRequest> accepted = parcelRequestRepository.findByTripIdIn(tripIds).stream()
                .filter(request -> "accepted".equals(request.getStatus()))
                .toList();
        Set<UUID> paidRequestIds = paidRequestIds(accepted);
        Map<UUID, BigDecimal> paidKg = new HashMap<>();
        for (ParcelRequest request : accepted) {
            if (paidRequestIds.contains(request.getId())) {
                paidKg.merge(request.getTripId(), request.getWeightKg(), BigDecimal::add);
            }
        }
        Set<UUID> filled = new HashSet<>();
        for (Trip trip : trips) {
            BigDecimal paid = paidKg.getOrDefault(trip.getId(), BigDecimal.ZERO);
            BigDecimal offered = trip.getRemainingKg().add(paid);
            if (offered.signum() > 0 && paid.compareTo(offered) >= 0) {
                filled.add(trip.getId());
            }
        }
        return filled;
    }

    private Set<UUID> paidRequestIds(List<ParcelRequest> accepted) {
        if (accepted.isEmpty()) {
            return Set.of();
        }
        return shipmentRepository.findByRequestIdInAndPaidTrue(
                accepted.stream().map(ParcelRequest::getId).toList()
        ).stream().map(Shipment::getRequestId).collect(Collectors.toSet());
    }
}
