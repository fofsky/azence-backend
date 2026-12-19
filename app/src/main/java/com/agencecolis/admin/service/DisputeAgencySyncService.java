package com.agencecolis.admin.service;

import com.agencecolis.admin.domain.Dispute;
import com.agencecolis.admin.repo.DisputeRepository;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.ShipmentDispute;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentDisputeRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DisputeAgencySyncService {

    private final DisputeRepository disputeRepository;
    private final ShipmentDisputeRepository shipmentDisputes;
    private final ShipmentRepository shipments;
    private final ParcelRequestRepository requests;
    private final TripRepository trips;
    private final AdminDisputeIngestService adminDisputeIngestService;

    @Transactional
    public void reconcileAllResolved() {
        for (ShipmentDispute row : shipmentDisputes.findByStatus("RESOLVED")) {
            syncFromShipmentDispute(row);
        }
    }

    @Transactional
    public void syncFromShipmentDispute(ShipmentDispute row) {
        Dispute dispute = findAdminDispute(row)
                .orElseGet(() -> createAdminMirror(row));
        apply(dispute, row, row.getUpdatedAt());
    }

    private java.util.Optional<Dispute> findAdminDispute(ShipmentDispute row) {
        return disputeRepository.findById(row.getId())
                .or(() -> disputeRepository.findByShipmentDisputeId(row.getId()));
    }

    private Dispute createAdminMirror(ShipmentDispute row) {
        LinkedShipment linked = load(row.getShipmentId());
        adminDisputeIngestService.ingestBlockedParcel(
                row.getId(),
                row.getShipperId(),
                row.getProviderId(),
                linked.shipment().getTrackingCode(),
                tripLabel(linked.trip()),
                row.getReason(),
                row.getExplanation(),
                row.getCreatedAt()
        );
        return disputeRepository.findById(row.getId())
                .orElseThrow(() -> new NotFoundException("Admin dispute mirror could not be created."));
    }

    private void apply(Dispute dispute, ShipmentDispute row, Instant resolvedAt) {
        if ("closed".equalsIgnoreCase(dispute.getStatus())) {
            return;
        }
        if (!"RESOLVED".equals(row.getStatus())) {
            return;
        }
        if (dispute.getShipmentDisputeId() == null) {
            dispute.linkShipmentDispute(row.getId());
        }
        dispute.recordAgencyResolution(resolvedAt, row.getClosureMotif(), row.getRefundedAmountCents());
    }

    private LinkedShipment load(UUID shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        ParcelRequest request = requests.findById(shipment.getRequestId())
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        Trip trip = trips.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        return new LinkedShipment(shipment, request, trip);
    }

    private static String tripLabel(Trip trip) {
        return trip.getDepartureCity() + " → " + trip.getDestinationCity();
    }

    private record LinkedShipment(Shipment shipment, ParcelRequest request, Trip trip) {
    }
}