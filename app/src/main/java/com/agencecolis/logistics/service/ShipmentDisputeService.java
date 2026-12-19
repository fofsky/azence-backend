package com.agencecolis.logistics.service;

import com.agencecolis.admin.service.AdminDisputeIngestService;
import com.agencecolis.admin.service.DisputeAgencySyncService;
import com.agencecolis.identity.AgencyNames;
import com.agencecolis.identity.ShipperNames;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.ShipmentDispute;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentDisputeRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.payments.service.ParcelChargeRefundService;
import com.agencecolis.payments.service.StripePaymentCardService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.search.DisputeReferenceQuery;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShipmentDisputeService {

    private final ShipmentDisputeRepository disputes;
    private final ShipmentRepository shipments;
    private final ParcelRequestRepository requests;
    private final TripRepository trips;
    private final AgencyNames agencyNames;
    private final ShipperNames shipperNames;
    private final AdminDisputeIngestService adminDisputeIngestService;
    private final DisputeAgencySyncService disputeAgencySyncService;
    private final ParcelChargeRefundService parcelChargeRefundService;
    private final StripePaymentCardService stripePaymentCardService;

    @Transactional
    public ShipmentDisputeView submit(JwtPrincipal principal, UUID shipmentId, String reason, String explanation) {
        requireShipper(principal);
        LinkedShipment linked = load(shipmentId);
        if (!linked.request().getShipperId().equals(principal.id())) {
            throw new ForbiddenException("Only the shipper can open a dispute.");
        }
        if (!linked.shipment().isPaid()) {
            throw new BadRequestException("Shipment is not paid.");
        }
        if (disputes.findByShipmentId(shipmentId).isPresent()) {
            throw new BadRequestException("This shipment already has a dispute.");
        }
        String storedReason = storedReason(reason);
        String text = cleanExplanation(explanation);
        Instant now = Instant.now();
        UUID disputeId = UUID.randomUUID();
        ShipmentDispute saved = disputes.save(new ShipmentDispute(
                disputeId,
                shipmentId,
                linked.request().getShipperId(),
                linked.trip().getProviderId(),
                storedReason,
                text,
                now
        ));
        adminDisputeIngestService.ingestBlockedParcel(
                disputeId,
                linked.request().getShipperId(),
                linked.trip().getProviderId(),
                linked.shipment().getTrackingCode(),
                tripLabel(linked.trip()),
                storedReason,
                text,
                now
        );
        return toShipperView(saved, linked);
    }

    @Transactional(readOnly = true)
    public Optional<ShipmentDisputeView> forShipment(JwtPrincipal principal, UUID shipmentId) {
        requireShipper(principal);
        LinkedShipment linked = load(shipmentId);
        if (!linked.request().getShipperId().equals(principal.id())) {
            throw new ForbiddenException("Only the shipper can open a dispute.");
        }
        return disputes.findByShipmentId(shipmentId).map(row -> toShipperView(row, linked));
    }

    @Transactional(readOnly = true)
    public List<AgencyDisputeView> listForAgency(JwtPrincipal principal, String reference) {
        requireAgency(principal);
        DisputeReferenceQuery ref = DisputeReferenceQuery.parse(reference);
        List<ShipmentDispute> rows = resolveAgencyDisputes(principal.id(), ref);
        List<UUID> shipperIds = rows.stream().map(ShipmentDispute::getShipperId).distinct().toList();
        Map<UUID, String> names = shipperNames.namesById(shipperIds);
        Map<UUID, String> phones = shipperNames.phonesById(shipperIds);
        return rows.stream()
                .map(row -> toAgencyView(row, load(row.getShipmentId()), names, phones))
                .toList();
    }

    @Transactional
    public AgencyDisputeView markInReview(JwtPrincipal principal, UUID disputeId) {
        requireAgency(principal);
        ShipmentDispute row = owned(principal, disputeId);
        if ("OPEN".equals(row.getStatus())) {
            row.markInReview(Instant.now());
        } else if (!"IN_REVIEW".equals(row.getStatus())) {
            throw new BadRequestException("Dispute cannot be updated.");
        }
        return toAgencyView(row, load(row.getShipmentId()), namesOf(row), phonesOf(row));
    }

    @Transactional
    public AgencyDisputeView close(JwtPrincipal principal, UUID disputeId, String motif) {
        requireAgency(principal);
        ShipmentDispute row = owned(principal, disputeId);
        if (!"OPEN".equals(row.getStatus()) && !"IN_REVIEW".equals(row.getStatus())) {
            throw new BadRequestException("Dispute cannot be closed.");
        }
        String text = motif == null ? "" : motif.trim();
        if (text.isBlank()) {
            throw new BadRequestException("Closure motif required.");
        }
        if (text.length() > 500) {
            throw new BadRequestException("Closure motif required.");
        }
        Instant now = Instant.now();
        row.resolve(text, now);
        disputeAgencySyncService.syncFromShipmentDispute(row);
        return toAgencyView(row, load(row.getShipmentId()), namesOf(row), phonesOf(row));
    }

    @Transactional
    public AgencyDisputeView refund(JwtPrincipal principal, UUID disputeId, long amountCents) {
        requireAgency(principal);
        ShipmentDispute row = owned(principal, disputeId);
        if (row.getRefundedAmountCents() != null) {
            throw new BadRequestException("Invalid refund amount.");
        }
        if (amountCents <= 0) {
            throw new BadRequestException("Invalid refund amount.");
        }
        LinkedShipment linked = load(row.getShipmentId());
        long paid = paidCents(linked.request());
        if (amountCents > paid) {
            throw new BadRequestException("Refund exceeds paid amount.");
        }
        parcelChargeRefundService.refundRequest(linked.request().getId(), amountCents, "agency");
        Instant now = Instant.now();
        row.recordRefund(amountCents, now);
        disputeAgencySyncService.syncFromShipmentDispute(row);
        return toAgencyView(row, linked, namesOf(row), phonesOf(row));
    }

    private ShipmentDispute owned(JwtPrincipal principal, UUID disputeId) {
        ShipmentDispute row = disputes.findById(disputeId)
                .orElseThrow(() -> new NotFoundException("Dispute not found."));
        if (!row.getProviderId().equals(principal.id())) {
            throw new NotFoundException("Dispute not found.");
        }
        return row;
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

    private Map<UUID, String> namesOf(ShipmentDispute row) {
        return shipperNames.namesById(List.of(row.getShipperId()));
    }

    private Map<UUID, String> phonesOf(ShipmentDispute row) {
        return shipperNames.phonesById(List.of(row.getShipperId()));
    }

    private AgencyDisputeView toAgencyView(
            ShipmentDispute row,
            LinkedShipment linked,
            Map<UUID, String> names,
            Map<UUID, String> phones
    ) {
        Optional<StripePaymentCardService.Card> card = stripePaymentCardService.forParcelRequest(linked.request().getId());
        return new AgencyDisputeView(
                row.getId(),
                row.getCreatedAt(),
                row.getUpdatedAt(),
                names.getOrDefault(row.getShipperId(), "Expéditeur"),
                phones.get(row.getShipperId()),
                linked.shipment().getTrackingCode(),
                tripLabel(linked.trip()),
                row.getReason(),
                row.getStatus(),
                row.getExplanation(),
                linked.request().getWeightKg(),
                paidCents(linked.request()),
                card.map(StripePaymentCardService.Card::brand).orElse(null),
                card.map(StripePaymentCardService.Card::last4).orElse(null),
                row.getRefundedAmountCents(),
                row.getClosureMotif()
        );
    }

    private ShipmentDisputeView toShipperView(ShipmentDispute row, LinkedShipment linked) {
        String decision = null;
        String response = null;
        Instant resolvedAt = null;
        if ("RESOLVED".equals(row.getStatus())) {
            resolvedAt = row.getUpdatedAt();
            if (row.getRefundedAmountCents() != null) {
                decision = "Remboursement enregistré";
            } else {
                decision = "Dossier clôturé";
            }
            response = row.getClosureMotif() == null ? "" : row.getClosureMotif();
        }
        return new ShipmentDisputeView(
                row.getId(),
                row.getShipmentId(),
                linked.shipment().getTrackingCode(),
                row.getProviderId(),
                agencyName(row.getProviderId()),
                shipperReason(row.getReason()),
                row.getExplanation(),
                shipperStatus(row.getStatus()),
                row.getCreatedAt(),
                true,
                false,
                resolvedAt == null ? null : new DisputeResolution("agency", decision, response, resolvedAt)
        );
    }

    private String agencyName(UUID providerId) {
        return agencyNames.displayName(providerId);
    }

    private static long paidCents(ParcelRequest request) {
        return request.getAmountCents() == null ? 0L : request.getAmountCents();
    }

    private static String tripLabel(Trip trip) {
        return trip.getDepartureCity() + " → " + trip.getDestinationCity();
    }

    private static String storedReason(String reason) {
        if (reason == null) {
            throw new BadRequestException("Dispute reason is required.");
        }
        return switch (reason.trim().toLowerCase(Locale.ROOT)) {
            case "lost" -> "LOST";
            case "damaged", "damaged_parcel" -> "DAMAGED";
            case "wrong_item", "wrong_content" -> "WRONG_CONTENT";
            case "other" -> "OTHER";
            default -> throw new BadRequestException("Dispute reason is required.");
        };
    }

    private static String shipperReason(String stored) {
        return switch (stored) {
            case "LOST" -> "lost";
            case "DAMAGED" -> "damaged";
            case "WRONG_CONTENT" -> "wrong_item";
            default -> "other";
        };
    }

    private static String shipperStatus(String stored) {
        return switch (stored) {
            case "IN_REVIEW" -> "agency_review";
            case "RESOLVED" -> "resolved";
            case "CLOSED" -> "closed";
            default -> "submitted";
        };
    }

    private static String cleanExplanation(String explanation) {
        String text = explanation == null ? "" : explanation.trim();
        if (text.length() < 10 || text.length() > 2000) {
            throw new BadRequestException("Explanation must be between 10 and 2000 characters.");
        }
        return text;
    }

    private static void requireShipper(JwtPrincipal principal) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper account required.");
        }
    }

    private static void requireAgency(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER || principal.kind() != ProviderKind.AGENCY) {
            throw new ForbiddenException("Agency account required.");
        }
    }

    private List<ShipmentDispute> resolveAgencyDisputes(UUID providerId, DisputeReferenceQuery ref) {
        if (ref.isEmpty()) {
            return disputes.findByProviderIdOrderByCreatedAtDesc(providerId);
        }
        if (ref.exactUuid() != null) {
            return disputes.findByProviderIdAndId(providerId, ref.exactUuid());
        }
        if (ref.tooShortToSearch()) {
            return List.of();
        }
        return disputes.findByProviderAndReferenceFragment(
                providerId,
                ref.hexNeedle(),
                ref.trackingNeedle(),
                ref.minHexFragment(),
                ref.minUuidFragment(),
                ref.minTrackingFragment()
        );
    }

    private record LinkedShipment(Shipment shipment, ParcelRequest request, Trip trip) {
    }

    public record AgencyDisputeView(
            UUID id,
            Instant createdAt,
            Instant updatedAt,
            String shipperName,
            String shipperPhone,
            String trackingCode,
            String tripLabel,
            String reason,
            String status,
            String message,
            BigDecimal weightKg,
            long paidAmountCents,
            String paymentCardBrand,
            String paymentCardLast4,
            Long refundedAmountCents,
            String closureMotif
    ) {
    }

    public record DisputeResolution(
            String resolvedBy,
            String decision,
            String responseMessage,
            Instant resolvedAt
    ) {
    }

    public record ShipmentDisputeView(
            UUID id,
            UUID shipmentId,
            String trackingCode,
            UUID agencyId,
            String agencyName,
            String reason,
            String explanation,
            String status,
            Instant createdAt,
            boolean notifiedAgency,
            boolean notifiedAdmin,
            DisputeResolution resolution
    ) {
    }
}
