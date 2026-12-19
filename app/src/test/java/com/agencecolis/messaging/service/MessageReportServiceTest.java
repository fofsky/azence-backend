package com.agencecolis.messaging.service;

import com.agencecolis.admin.service.AdminDisputeIngestService;
import com.agencecolis.messaging.domain.Message;
import com.agencecolis.messaging.domain.MessageThread;
import com.agencecolis.messaging.repo.MessageReportRepository;
import com.agencecolis.messaging.repo.MessageRepository;
import com.agencecolis.messaging.repo.MessageThreadRepository;
import com.agencecolis.messaging.repo.ThreadParticipantRepository;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageReportServiceTest {

    @Mock
    private MessageThreadRepository threadRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private ThreadParticipantRepository participantRepository;
    @Mock
    private MessageReportRepository messageReportRepository;
    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private ParcelRequestRepository parcelRequestRepository;
    @Mock
    private TripRepository tripRepository;
    @Mock
    private AdminDisputeIngestService adminDisputeIngestService;

    @InjectMocks
    private MessageReportService service;

    @Test
    void rejectsReportingOwnMessage() {
        UUID threadId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        JwtPrincipal principal = new JwtPrincipal(authorId, "shipper@test.com", Role.SHIPPER, null);
        MessageThread thread = new MessageThread(threadId, "SHIPMENT", UUID.randomUUID());
        Message message = new Message(
                messageId,
                threadId,
                Role.PROVIDER.name(),
                authorId,
                "hello",
                null,
                Instant.now()
        );
        when(threadRepository.findById(threadId)).thenReturn(Optional.of(thread));
        when(participantRepository.existsByThreadIdAndUserId(threadId, authorId)).thenReturn(true);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));

        assertThrows(BadRequestException.class, () -> service.report(principal, threadId, messageId, "abcdefghij"));
    }
}