package com.agencecolis.messaging.service;

import com.agencecolis.messaging.domain.Message;
import com.agencecolis.messaging.domain.MessageThread;
import com.agencecolis.messaging.domain.ThreadParticipant;
import com.agencecolis.messaging.repo.MessageRepository;
import com.agencecolis.messaging.repo.MessageThreadRepository;
import com.agencecolis.messaging.repo.ThreadParticipantRepository;
import com.agencecolis.messaging.web.dto.MessageCreatedResponse;
import com.agencecolis.messaging.web.dto.ThreadDetailResponse;
import com.agencecolis.messaging.web.dto.ThreadSummaryResponse;
import com.agencecolis.messaging.websocket.LiveMessagePublisher;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.notification.push.ShipperPushPublisher;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MessagingService {

    private final MessageThreadRepository threadRepository;
    private final ThreadParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final LiveMessagePublisher liveMessagePublisher;
    private final ShipperPushPublisher shipperPushPublisher;
    private final ShipmentRepository shipmentRepository;
    private final ParcelRequestRepository parcelRequestRepository;

    @Transactional
    public ThreadDetailResponse open(JwtPrincipal principal, String subjectType, UUID subjectId, UUID peerUserId) {
        if (peerUserId == null) {
            throw new BadRequestException("peerUserId is required to establish the conversation.");
        }
        if (peerUserId.equals(principal.id())) {
            throw new BadRequestException("peerUserId must be the other participant.");
        }
        MessageThread thread = threadRepository.findBySubjectTypeAndSubjectId(subjectType, subjectId)
                .orElseGet(() -> threadRepository.save(new MessageThread(UUID.randomUUID(), subjectType, subjectId)));
        ensureParticipant(thread.getId(), principal.id(), principal.role().name());
        ensureParticipant(thread.getId(), peerUserId, oppositeRole(principal.role()));
        return toDetail(thread);
    }

    @Transactional
    public ThreadDetailResponse ensureShipmentThread(UUID shipmentId, UUID shipperId, UUID providerId) {
        MessageThread thread = threadRepository.findBySubjectTypeAndSubjectId("SHIPMENT", shipmentId)
                .orElseGet(() -> threadRepository.save(new MessageThread(UUID.randomUUID(), "SHIPMENT", shipmentId)));
        ensureParticipant(thread.getId(), shipperId, Role.SHIPPER.name());
        ensureParticipant(thread.getId(), providerId, Role.PROVIDER.name());
        return toDetail(thread);
    }

    @Transactional(readOnly = true)
    public List<ThreadSummaryResponse> inbox(JwtPrincipal principal) {
        return participantRepository.findByUserId(principal.id()).stream()
                .map(p -> threadRepository.findById(p.getThreadId()).orElse(null))
                .filter(t -> t != null)
                .map(thread -> {
                    List<Message> messages = messageRepository.findByThreadIdOrderBySentAtAsc(thread.getId());
                    Message last = messages.isEmpty() ? null : messages.get(messages.size() - 1);
                    return new ThreadSummaryResponse(
                            thread.getId(),
                            thread.getSubjectType(),
                            thread.getSubjectId(),
                            last == null ? null : last.getBody(),
                            last == null ? null : last.getSentAt()
                    );
                })
                .sorted(Comparator.comparing(
                        ThreadSummaryResponse::lastMessageAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ThreadDetailResponse get(JwtPrincipal principal, UUID threadId) {
        MessageThread thread = requireParticipantThread(principal, threadId);
        return toDetail(thread);
    }

    @Transactional
    public MessageCreatedResponse post(JwtPrincipal principal, UUID threadId, String text, String imageKey) {
        MessageThread thread = requireParticipantThread(principal, threadId);
        Message message = messageRepository.save(new Message(
                UUID.randomUUID(),
                threadId,
                principal.role().name(),
                principal.id(),
                text,
                imageKey,
                Instant.now()
        ));
        MessageCreatedResponse response = new MessageCreatedResponse(
                message.getId(),
                message.getThreadId(),
                message.getAuthorId(),
                message.getAuthorRole(),
                message.getBody(),
                message.getImageKey(),
                message.getSentAt()
        );
        liveMessagePublisher.publish(threadId, response);
        if (!Role.SHIPPER.name().equals(principal.role().name())) {
            String body = messageExcerpt(message.getBody());
            String path = chatPath(thread);
            for (ThreadParticipant participant : participantRepository.findByThreadId(threadId)) {
                if (Role.SHIPPER.name().equals(participant.getRole())
                        && !participant.getUserId().equals(principal.id())) {
                    shipperPushPublisher.notify(participant.getUserId(), "Nouveau message", body, path);
                }
            }
        }
        return response;
    }

    private String chatPath(MessageThread thread) {
        if ("SHIPMENT".equals(thread.getSubjectType())) {
            return shipmentRepository.findById(thread.getSubjectId())
                    .flatMap(shipment -> parcelRequestRepository.findById(shipment.getRequestId()))
                    .map(request -> "/chat/" + request.getTripId())
                    .orElse("/chat/" + thread.getSubjectId());
        }
        return "/chat/" + thread.getSubjectId();
    }

    private static String messageExcerpt(String text) {
        if (text == null || text.isBlank()) {
            return "L'agence vous a envoyé un message.";
        }
        String flat = text.trim().replaceAll("\\s+", " ");
        return flat.length() > 80 ? flat.substring(0, 77) + "…" : flat;
    }

    private void ensureParticipant(UUID threadId, UUID userId, String role) {
        if (!participantRepository.existsByThreadIdAndUserId(threadId, userId)) {
            participantRepository.save(new ThreadParticipant(threadId, userId, role));
        }
    }

    private MessageThread requireParticipantThread(JwtPrincipal principal, UUID threadId) {
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new NotFoundException("Thread not found."));
        if (!participantRepository.existsByThreadIdAndUserId(threadId, principal.id())) {
            throw new ForbiddenException("You are not a participant of this thread.");
        }
        return thread;
    }

    private static String oppositeRole(Role role) {
        return role == Role.SHIPPER ? Role.PROVIDER.name() : Role.SHIPPER.name();
    }

    private ThreadDetailResponse toDetail(MessageThread thread) {
        List<ThreadDetailResponse.MessageResponse> messages = messageRepository
                .findByThreadIdOrderBySentAtAsc(thread.getId())
                .stream()
                .map(m -> new ThreadDetailResponse.MessageResponse(
                        m.getId(),
                        m.getAuthorId(),
                        m.getAuthorRole(),
                        m.getBody(),
                        m.getImageKey(),
                        m.getSentAt()
                ))
                .toList();
        return new ThreadDetailResponse(thread.getId(), thread.getSubjectType(), thread.getSubjectId(), messages);
    }
}
