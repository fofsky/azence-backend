package com.agencecolis.admin.service;

import com.agencecolis.admin.domain.Dispute;
import com.agencecolis.admin.repo.DisputeRepository;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminDisputeIngestService {

    private final DisputeRepository disputeRepository;
    private final ProfileRepository profileRepository;
    private final AdminJournal adminJournal;

    @Transactional
    public void ingestBlockedParcel(
            UUID disputeId,
            UUID shipperId,
            UUID providerUserId,
            String shipmentReference,
            String routeLabel,
            String reason,
            String explanation,
            Instant openedAt
    ) {
        if (disputeRepository.existsById(disputeId)) {
            return;
        }
        UUID profileId = requireProfileId(providerUserId);
        String subject = "Colis bloqué / " + shipmentReference;
        String summary = reason + (explanation == null || explanation.isBlank() ? "" : " — " + explanation.trim());
        Dispute dispute = saveOpenDispute(
                disputeId,
                "blocked_parcel",
                subject,
                summary,
                shipperId,
                profileId,
                routeLabel,
                "/shipments/" + shipmentReference,
                openedAt
        );
        dispute.linkShipmentDispute(disputeId);
        disputeRepository.save(dispute);
        journalOpened(dispute);
    }

    @Transactional
    public void ingestContestedRefusal(
            UUID disputeId,
            UUID requestId,
            UUID shipperId,
            UUID providerUserId,
            String routeLabel,
            String refusalReason,
            String explanation,
            Instant openedAt
    ) {
        if (disputeRepository.findByContestedRequestId(requestId).isPresent() || disputeRepository.existsById(disputeId)) {
            return;
        }
        UUID profileId = requireProfileId(providerUserId);
        String subject = "Refus contesté / " + routeLabel;
        String summary = buildSummary(refusalReason, explanation);
        Dispute dispute = saveOpenDispute(
                disputeId,
                "contested_refusal",
                subject,
                summary,
                shipperId,
                profileId,
                routeLabel,
                "/requests/" + requestId,
                openedAt
        );
        dispute.linkContestedRequest(requestId);
        disputeRepository.save(dispute);
        journalOpened(dispute);
    }

    @Transactional
    public void ingestReportedMessage(
            UUID disputeId,
            UUID messageId,
            UUID shipperId,
            UUID providerUserId,
            String targetLabel,
            String targetPath,
            String messageExcerpt,
            String reason,
            Instant openedAt
    ) {
        if (disputeRepository.findByReportedMessageId(messageId).isPresent() || disputeRepository.existsById(disputeId)) {
            return;
        }
        UUID profileId = requireProfileId(providerUserId);
        String subject = "Message signalé / " + targetLabel;
        String summary = buildSummary(messageExcerpt, reason);
        Dispute dispute = saveOpenDispute(
                disputeId,
                "reported_message",
                subject,
                summary,
                shipperId,
                profileId,
                targetLabel,
                targetPath,
                openedAt
        );
        dispute.linkReportedMessage(messageId);
        disputeRepository.save(dispute);
        journalOpened(dispute);
    }

    private Dispute saveOpenDispute(
            UUID disputeId,
            String kind,
            String subject,
            String summary,
            UUID shipperId,
            UUID profileId,
            String targetLabel,
            String targetPath,
            Instant openedAt
    ) {
        return new Dispute(
                disputeId,
                kind,
                trim(subject, 240),
                trim(summary, 500),
                shipperId,
                profileId,
                trim(targetLabel, 240),
                targetPath,
                openedAt
        );
    }

    private UUID requireProfileId(UUID providerUserId) {
        return profileRepository.findByUserId(providerUserId)
                .map(Profile::getId)
                .orElseThrow(() -> new NotFoundException("Agency profile not found."));
    }

    private void journalOpened(Dispute dispute) {
        adminJournal.recordSystem("dispute_opened", dispute.getSubject(), "/disputes/" + dispute.getId());
    }

    private static String buildSummary(String left, String right) {
        String a = left == null ? "" : left.trim();
        String b = right == null ? "" : right.trim();
        String summary = a.isEmpty() ? b : b.isEmpty() ? a : a + " — " + b;
        return trim(summary, 500);
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, max - 3) + "...";
    }
}