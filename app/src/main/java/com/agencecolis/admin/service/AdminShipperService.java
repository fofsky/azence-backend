package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.web.dto.AdminShipperResponse;
import com.agencecolis.admin.web.dto.AdminShipperResponse.Shipment;
import com.agencecolis.identity.AccountAccess;
import com.agencecolis.identity.ShipperDirectory;
import com.agencecolis.identity.ShipperDirectory.Card;
import com.agencecolis.logistics.ShipperActivity;
import com.agencecolis.logistics.ShipperActivity.Activity;
import com.agencecolis.logistics.ShipperActivity.Parcel;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.ProviderNames;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminShipperService {

    private final ShipperDirectory shipperDirectory;
    private final ShipperActivity shipperActivity;
    private final ProviderNames providerNames;
    private final AccountAccess accountAccess;
    private final AdminJournal adminJournal;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public List<AdminShipperResponse> list(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.SHIPPERS_READ);
        List<Card> cards = shipperDirectory.list();
        return assemble(cards);
    }

    @Transactional(readOnly = true)
    public AdminShipperResponse get(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.SHIPPERS_READ);
        return present(id);
    }

    @Transactional
    public AdminShipperResponse setSuspended(JwtPrincipal principal, UUID id, boolean suspended, String reason) {
        adminAccess.require(principal, AdminPermission.SHIPPERS_UPDATE);
        return applySuspension(principal, id, suspended, reason);
    }

    @Transactional
    public AdminShipperResponse applySuspension(JwtPrincipal principal, UUID id, boolean suspended, String reason) {
        shipperDirectory.setSuspended(id, suspended, reason);
        accountAccess.apply(id, suspended ? "suspended" : "active");
        if (suspended) {
            Card card = shipperDirectory.require(id);
            adminJournal.record(principal, "suspended", card.fullName(), "/shippers/" + id);
        }
        return present(id);
    }

    private AdminShipperResponse present(UUID id) {
        return assemble(List.of(shipperDirectory.require(id))).getFirst();
    }

    private List<AdminShipperResponse> assemble(List<Card> cards) {
        Map<UUID, Activity> activity = shipperActivity.forShippers(cards.stream().map(Card::id).toList());
        List<UUID> providerIds = activity.values().stream()
                .flatMap(item -> item.parcels().stream())
                .map(Parcel::providerId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        Map<UUID, String> names = providerNames.namesByUserId(providerIds);
        return cards.stream()
                .map(card -> toResponse(card, activity.get(card.id()), names))
                .sorted(Comparator.comparing(AdminShipperResponse::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static AdminShipperResponse toResponse(Card card, Activity activity, Map<UUID, String> names) {
        Activity current = activity == null ? new Activity(0, List.of()) : activity;
        List<Shipment> shipments = current.parcels().stream()
                .map(parcel -> new Shipment(
                        parcel.reference(),
                        parcel.route(),
                        parcel.providerId() == null ? "" : names.getOrDefault(parcel.providerId(), ""),
                        parcel.on(),
                        parcel.step(),
                        parcel.paid()
                ))
                .toList();
        return new AdminShipperResponse(
                card.id(),
                card.fullName(),
                card.email(),
                card.phone(),
                card.city(),
                card.country(),
                current.requestCount(),
                shipments,
                card.suspended(),
                card.suspensionReason()
        );
    }

}
