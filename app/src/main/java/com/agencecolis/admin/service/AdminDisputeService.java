package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.domain.Dispute;
import com.agencecolis.admin.domain.DisputeNote;
import com.agencecolis.admin.repo.DisputeNoteRepository;
import com.agencecolis.admin.repo.DisputeRepository;
import com.agencecolis.admin.web.dto.AdminDisputeResponse;
import com.agencecolis.admin.web.dto.AdminDisputeResponse.Note;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.service.MoneyStepUpService;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.ShipmentDispute;
import com.agencecolis.logistics.repo.ShipmentDisputeRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.payments.service.ParcelChargeRefundService;
import com.agencecolis.payments.service.StripePaymentCardService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.search.DisputeReferenceQuery;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.service.AdminProviderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminDisputeService {

    private final DisputeRepository disputeRepository;
    private final DisputeNoteRepository disputeNoteRepository;
    private final AdminProviderService adminProviderService;
    private final AdminShipperService adminShipperService;
    private final AdminJournal adminJournal;
    private final UserRepository userRepository;
    private final DisputeAgencySyncService disputeAgencySyncService;
    private final MoneyStepUpService moneyStepUpService;
    private final AdminAccess adminAccess;
    private final ShipmentDisputeRepository shipmentDisputeRepository;
    private final ShipmentRepository shipmentRepository;
    private final ChargeRepository chargeRepository;
    private final ParcelChargeRefundService parcelChargeRefundService;
    private final AdminDisputeNotificationService disputeNotificationService;
    private final StripePaymentCardService stripePaymentCardService;

    @Transactional
    public List<AdminDisputeResponse> list(JwtPrincipal principal, String reference) {
        adminAccess.require(principal, AdminPermission.DISPUTES_READ);
        disputeAgencySyncService.reconcileAllResolved();
        DisputeReferenceQuery ref = DisputeReferenceQuery.parse(reference);
        List<Dispute> disputes = resolveDisputes(ref);
        Instant now = Instant.now();
        for (Dispute dispute : disputes) {
            if (dispute.applyOversightExpiry(now)) {
                adminJournal.recordSystem("dispute_auto_closed", dispute.getSubject(), "/disputes/" + dispute.getId());
            }
        }
        return disputes.stream().map(this::toResponse).toList();
    }

    @Transactional
    public AdminDisputeResponse get(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.DISPUTES_READ);
        disputeAgencySyncService.reconcileAllResolved();
        Dispute dispute = requireDispute(id);
        if (dispute.applyOversightExpiry(Instant.now())) {
            adminJournal.recordSystem("dispute_auto_closed", dispute.getSubject(), "/disputes/" + dispute.getId());
        }
        return toResponse(dispute);
    }

    @Transactional
    public AdminDisputeResponse takeCharge(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.DISPUTES_UPDATE);
        Dispute dispute = requireDispute(id);
        dispute.takeCharge();
        disputeNotificationService.notifyTakenCharge(dispute);
        return toResponse(dispute);
    }

    @Transactional
    public AdminDisputeResponse addNote(JwtPrincipal principal, UUID id, String text) {
        adminAccess.require(principal, AdminPermission.DISPUTES_UPDATE);
        Dispute dispute = requireDispute(id);
        if (text == null || text.isBlank()) {
            throw new BadRequestException("Note text is required.");
        }
        if ("closed".equalsIgnoreCase(dispute.getStatus())) {
            throw new BadRequestException("Closed disputes cannot be updated.");
        }
        String author = operatorLabel(principal);
        disputeNoteRepository.save(new DisputeNote(
                UUID.randomUUID(),
                dispute.getId(),
                author,
                text.trim(),
                Instant.now()
        ));
        return toResponse(dispute);
    }

    @Transactional
    public AdminDisputeResponse close(
            JwtPrincipal principal,
            UUID id,
            String decision,
            String refundPayer,
            String reason
    ) {
        adminAccess.require(principal, AdminPermission.DISPUTES_UPDATE);
        Dispute dispute = requireDispute(id);
        String status = dispute.getStatus() == null ? "" : dispute.getStatus().toLowerCase(Locale.ROOT);
        if ("closed".equals(status)) {
            throw new BadRequestException("Dispute is already closed.");
        }
        if ("agency_resolved".equals(status)) {
            Instant until = dispute.getAdminOversightUntil();
            if (until != null && Instant.now().isAfter(until)) {
                throw new BadRequestException("Oversight window has expired.");
            }
        } else if (!"open".equals(status) && !"progress".equals(status)) {
            throw new BadRequestException("Dispute cannot be closed.");
        }
        String normalized = normalizeDecision(decision);
        if (normalized == null) {
            throw new BadRequestException("Invalid decision.");
        }
        String motif = reason == null ? "" : reason.trim();
        if (motif.isBlank()) {
            throw new BadRequestException("Close reason is required.");
        }
        String payer = null;
        if ("refund".equals(normalized)) {
            payer = normalizePayer(refundPayer);
            if (payer == null) {
                throw new BadRequestException("Refund payer is required.");
            }
            if (!"blocked_parcel".equalsIgnoreCase(dispute.getKind())) {
                throw new BadRequestException("Refund only applies to parcel disputes.");
            }
            moneyStepUpService.require(principal);
            executeParcelRefund(dispute, payer);
        }
        if ("suspend_agency".equals(normalized)) {
            adminProviderService.applySuspension(principal, dispute.getProviderProfileId(), true, motif);
        }
        if ("suspend_shipper".equals(normalized)) {
            adminShipperService.applySuspension(principal, dispute.getShipperId(), true, motif);
        }
        dispute.close(normalized, payer, motif);
        disputeNotificationService.notifyClosed(dispute, normalized, payer, motif, Instant.now().toEpochMilli());
        adminJournal.record(principal, "dispute_closed", dispute.getSubject(), "/disputes/" + dispute.getId());
        return toResponse(dispute);
    }

    private AdminDisputeResponse toResponse(Dispute dispute) {
        List<Note> notes = disputeNoteRepository.findByDisputeIdOrderByCreatedAtAsc(dispute.getId()).stream()
                .map(note -> new Note(
                        note.getId(),
                        note.getAuthorLabel(),
                        note.getBody(),
                        note.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate()
                ))
                .toList();
        boolean azenceReviewEngaged =
                "progress".equalsIgnoreCase(dispute.getStatus()) && dispute.getAgencyResolvedAt() != null;
        LocalDate agencyResolvedOn = dispute.getAgencyResolvedAt() == null
                ? null
                : dispute.getAgencyResolvedAt().atZone(ZoneOffset.UTC).toLocalDate();
        ParcelPaymentView parcelPayment = parcelPaymentView(dispute);
        return new AdminDisputeResponse(
                dispute.getId(),
                dispute.getKind(),
                dispute.getSubject(),
                dispute.getSummary(),
                dispute.getShipperId(),
                dispute.getProviderProfileId(),
                dispute.getTargetLabel(),
                dispute.getTargetPath(),
                dispute.getOpenedAt().atZone(ZoneOffset.UTC).toLocalDate(),
                dispute.getStatus(),
                notes,
                dispute.getDecision(),
                dispute.getRefundPayer(),
                dispute.getCloseReason(),
                dispute.getShipmentDisputeId(),
                agencyResolvedOn,
                dispute.getAgencyClosureMotif(),
                dispute.getAgencyRefundAmountCents(),
                dispute.getAdminOversightUntil(),
                azenceReviewEngaged,
                parcelPayment.paidAmountCents(),
                parcelPayment.cardBrand(),
                parcelPayment.cardLast4()
        );
    }

    private ParcelPaymentView parcelPaymentView(Dispute dispute) {
        if (!"blocked_parcel".equalsIgnoreCase(dispute.getKind()) || dispute.getShipmentDisputeId() == null) {
            return new ParcelPaymentView(null, null, null);
        }
        ShipmentDispute shipmentDispute = shipmentDisputeRepository.findById(dispute.getShipmentDisputeId()).orElse(null);
        if (shipmentDispute == null) {
            return new ParcelPaymentView(null, null, null);
        }
        Shipment shipment = shipmentRepository.findById(shipmentDispute.getShipmentId()).orElse(null);
        if (shipment == null) {
            return new ParcelPaymentView(null, null, null);
        }
        UUID requestId = shipment.getRequestId();
        Long paid = chargeRepository.findByRequestId(requestId).map(charge -> charge.getAmountCents()).orElse(null);
        Optional<StripePaymentCardService.Card> card = stripePaymentCardService.forParcelRequest(requestId);
        return new ParcelPaymentView(
                paid,
                card.map(StripePaymentCardService.Card::brand).orElse(null),
                card.map(StripePaymentCardService.Card::last4).orElse(null)
        );
    }

    private record ParcelPaymentView(Long paidAmountCents, String cardBrand, String cardLast4) {
    }

    private Dispute requireDispute(UUID id) {
        return disputeRepository.findById(id).orElseThrow(() -> new NotFoundException("Dispute not found."));
    }

    private String operatorLabel(JwtPrincipal principal) {
        return userRepository.findById(principal.id())
                .map(user -> user.getEmail() == null ? "" : user.getEmail())
                .filter(label -> !label.isBlank())
                .orElse("Administrateur");
    }

    private List<Dispute> resolveDisputes(DisputeReferenceQuery ref) {
        if (ref.isEmpty()) {
            return disputeRepository.findAllByOrderByOpenedAtDesc();
        }
        if (ref.exactUuid() != null) {
            return disputeRepository.findById(ref.exactUuid()).stream().toList();
        }
        if (ref.tooShortToSearch()) {
            return List.of();
        }
        return disputeRepository.findByReferenceFragmentOrderByOpenedAtDesc(
                ref.hexNeedle(),
                ref.trackingNeedle(),
                ref.minHexFragment(),
                ref.minUuidFragment(),
                ref.minTrackingFragment()
        );
    }

    private static String normalizeDecision(String decision) {
        if (decision == null) {
            return null;
        }
        String value = decision.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "refund", "suspend_agency", "suspend_shipper" -> value;
            default -> null;
        };
    }

    private void executeParcelRefund(Dispute dispute, String payer) {
        UUID shipmentDisputeId = dispute.getShipmentDisputeId();
        if (shipmentDisputeId == null) {
            throw new BadRequestException("Parcel dispute is not linked to a shipment.");
        }
        ShipmentDispute shipmentDispute = shipmentDisputeRepository.findById(shipmentDisputeId)
                .orElseThrow(() -> new NotFoundException("Shipment dispute not found."));
        Shipment shipment = shipmentRepository.findById(shipmentDispute.getShipmentId())
                .orElseThrow(() -> new NotFoundException("Shipment not found."));
        UUID requestId = shipment.getRequestId();
        long amountCents = chargeRepository.findByRequestId(requestId)
                .map(charge -> charge.getAmountCents())
                .orElseThrow(() -> new BadRequestException("Parcel payment not found for refund."));
        parcelChargeRefundService.refundRequest(requestId, amountCents, payer);
        dispute.recordAdminStripeRefund(amountCents);
        if (shipmentDispute.getRefundedAmountCents() == null) {
            shipmentDispute.recordRefund(amountCents, Instant.now());
        }
    }

    private static String normalizePayer(String payer) {
        if (payer == null) {
            return null;
        }
        String value = payer.trim().toLowerCase(Locale.ROOT);
        if ("agency".equals(value) || "azence".equals(value)) {
            return value;
        }
        return null;
    }

}