package com.agencecolis.messaging.service;

import com.agencecolis.admin.service.AdminDisputeIngestService;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.messaging.domain.Message;
import com.agencecolis.messaging.domain.MessageReport;
import com.agencecolis.messaging.domain.MessageThread;
import com.agencecolis.messaging.domain.ThreadParticipant;
import com.agencecolis.messaging.repo.MessageReportRepository;
import com.agencecolis.messaging.repo.MessageRepository;
import com.agencecolis.messaging.repo.MessageThreadRepository;
import com.agencecolis.messaging.repo.ThreadParticipantRepository;
import com.agencecolis.messaging.web.dto.ReportMessageResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MessageReportService {

    private final MessageThreadRepository threadRepository;
    private final MessageRepository messageRepository;
    private final ThreadParticipantRepository participantRepository;
    private final MessageReportRepository messageReportRepository;
    private final ShipmentRepository shipmentRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final AdminDisputeIngestService adminDisputeIngestService;

    @Transactional
    public ReportMessageResponse report(JwtPrincipal principal, UUID threadId, UUID messageId, String reason) {
        MessageThread thread = requireParticipantThread(principal, threadId);
        Message message = messageRepository.findById(messageId)
                .filter(item -> item.getThreadId().equals(threadId))
                .orElseThrow(() -> new NotFoundException("Message not found."));
        if (message.getAuthorId().equals(principal.id())) {
            throw new BadRequestException("You cannot report your own message.");
        }
        if (messageReportRepository.existsByMessageIdAndReporterUserId(messageId, principal.id())) {
            throw new BadRequestException("You already reported this message.");
        }
        String motif = cleanReason(reason);
        Participants participants = resolveParticipants(thread);
        Target target = resolveTarget(thread);
        Instant now = Instant.now();
        UUID disputeId = UUID.randomUUID();
        messageReportRepository.save(
                new MessageReport(disputeId, messageId, threadId, principal.id(), motif, now)
        );
        adminDisputeIngestService.ingestReportedMessage(
                disputeId,
                messageId,
                participants.shipperId(),
                participants.providerUserId(),
                target.label(),
                target.path(),
                message.getBody(),
                motif,
                now
        );
        return new ReportMessageResponse(disputeId, "open");
    }

    private MessageThread requireParticipantThread(JwtPrincipal principal, UUID threadId) {
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new NotFoundException("Thread not found."));
        if (!participantRepository.existsByThreadIdAndUserId(threadId, principal.id())) {
            throw new ForbiddenException("You are not a participant of this thread.");
        }
        return thread;
    }

    private Participants resolveParticipants(MessageThread thread) {
        List<ThreadParticipant> members = participantRepository.findByThreadId(thread.getId());
        UUID shipperId = members.stream()
                .filter(member -> Role.SHIPPER.name().equalsIgnoreCase(member.getRole()))
                .map(ThreadParticipant::getUserId)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Thread shipper not found."));
        UUID providerUserId = members.stream()
                .filter(member -> Role.PROVIDER.name().equalsIgnoreCase(member.getRole()))
                .map(ThreadParticipant::getUserId)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Thread provider not found."));
        return new Participants(shipperId, providerUserId);
    }

    private Target resolveTarget(MessageThread thread) {
        if ("SHIPMENT".equalsIgnoreCase(thread.getSubjectType())) {
            Shipment shipment = shipmentRepository.findById(thread.getSubjectId())
                    .orElseThrow(() -> new NotFoundException("Shipment not found."));
            ParcelRequest request = parcelRequestRepository.findById(shipment.getRequestId())
                    .orElseThrow(() -> new NotFoundException("Request not found."));
            Trip trip = tripRepository.findById(request.getTripId())
                    .orElseThrow(() -> new NotFoundException("Trip not found."));
            String label = trip.getDepartureCity() + " → " + trip.getDestinationCity();
            return new Target(label, "/shipments/" + shipment.getTrackingCode());
        }
        return new Target("Fil de discussion", "/disputes");
    }

    private static String cleanReason(String reason) {
        String text = reason == null ? "" : reason.trim();
        if (text.length() < 10 || text.length() > 500) {
            throw new BadRequestException("Reason must be between 10 and 500 characters.");
        }
        return text;
    }

    private record Participants(UUID shipperId, UUID providerUserId) {
    }

    private record Target(String label, String path) {
    }
}