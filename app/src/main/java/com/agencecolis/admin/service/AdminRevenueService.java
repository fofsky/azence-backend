package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.web.dto.AdminPayoutResponse;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.payments.domain.Charge;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminRevenueService {

    private final ShipmentRepository shipmentRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final ChargeRepository chargeRepository;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public List<AdminPayoutResponse> listPayouts(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.REVENUES_PARCELS_READ);
        List<Shipment> shipments = shipmentRepository.findAll().stream()
                .filter(Shipment::isPaid)
                .toList();
        if (shipments.isEmpty()) {
            return List.of();
        }
        Map<UUID, ParcelRequest> requests = parcelRequestRepository.findAllById(
                shipments.stream().map(Shipment::getRequestId).toList()
        ).stream().collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        Map<UUID, Trip> trips = tripRepository.findAllById(
                requests.values().stream().map(ParcelRequest::getTripId).distinct().toList()
        ).stream().collect(Collectors.toMap(Trip::getId, Function.identity()));

        List<AdminPayoutResponse> rows = new ArrayList<>();
        for (Shipment shipment : shipments) {
            ParcelRequest request = requests.get(shipment.getRequestId());
            if (request == null) {
                continue;
            }
            Trip trip = trips.get(request.getTripId());
            String route = trip == null
                    ? ""
                    : trip.getDepartureCity() + " → " + trip.getDestinationCity();
            Charge charge = chargeRepository.findByRequestId(request.getId()).orElse(null);
            String status = charge != null && "succeeded".equalsIgnoreCase(charge.getStatus()) ? "paid" : "pending";
            long amountCents = request.getAmountCents() == null ? 0L : request.getAmountCents();
            LocalDate on = payoutDate(shipment, charge);
            rows.add(new AdminPayoutResponse(
                    shipment.getTrackingCode(),
                    on,
                    route,
                    request.getWeightKg(),
                    amountCents,
                    status
            ));
        }
        rows.sort(Comparator.comparing(AdminPayoutResponse::on, Comparator.nullsLast(Comparator.reverseOrder())));
        return rows;
    }

    private static LocalDate payoutDate(Shipment shipment, Charge charge) {
        if (shipment.getPaidAt() != null) {
            return shipment.getPaidAt().atZone(ZoneOffset.UTC).toLocalDate();
        }
        return LocalDate.now(ZoneOffset.UTC);
    }

}