package com.agencecolis.logistics.service;

import com.agencecolis.admin.service.AdminDisputeIngestService;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.RequestContest;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.RequestContestRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestContestServiceTest {

    @Mock
    private ParcelRequestRepository parcelRequestRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private RequestContestRepository requestContestRepository;

    @Mock
    private AdminDisputeIngestService adminDisputeIngestService;

    @InjectMocks
    private RequestContestService service;

    @Test
    void rejectsContestFromNonShipper() {
        UUID requestId = UUID.randomUUID();
        JwtPrincipal principal = new JwtPrincipal(UUID.randomUUID(), "provider@test.com", Role.PROVIDER, null);
        assertThrows(ForbiddenException.class, () -> service.contest(principal, requestId, "abcdefghij"));
    }

    @Test
    void rejectsSecondContest() {
        UUID requestId = UUID.randomUUID();
        UUID shipperId = UUID.randomUUID();
        JwtPrincipal principal = new JwtPrincipal(shipperId, "shipper@test.com", Role.SHIPPER, null);
        ParcelRequest request = new ParcelRequest(
                requestId,
                UUID.randomUUID(),
                shipperId,
                "books",
                BigDecimal.ONE,
                "note",
                100,
                java.util.List.of()
        );
        request.refuse("too heavy");
        when(parcelRequestRepository.findById(requestId)).thenReturn(Optional.of(request));
        when(requestContestRepository.findByRequestId(requestId)).thenReturn(Optional.of(
                new RequestContest(UUID.randomUUID(), requestId, shipperId, "existing", Instant.now())
        ));

        assertThrows(BadRequestException.class, () -> service.contest(principal, requestId, "abcdefghijklmnop"));
        verify(adminDisputeIngestService, never()).ingestContestedRefusal(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void createsContestAndIngestsDispute() {
        UUID requestId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID shipperId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        JwtPrincipal principal = new JwtPrincipal(shipperId, "shipper@test.com", Role.SHIPPER, null);
        ParcelRequest request = new ParcelRequest(
                requestId,
                tripId,
                shipperId,
                "books",
                BigDecimal.ONE,
                "note",
                100,
                java.util.List.of()
        );
        request.refuse("too heavy");
        Trip trip = new Trip(
                tripId,
                providerId,
                "Montreal",
                "Dakar",
                java.time.LocalDate.now(),
                500,
                BigDecimal.valueOf(40),
                "123 Main",
                java.util.List.of("docs"),
                true
        );
        when(parcelRequestRepository.findById(requestId)).thenReturn(Optional.of(request));
        when(requestContestRepository.findByRequestId(requestId)).thenReturn(Optional.empty());
        when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));

        var response = service.contest(principal, requestId, "I disagree with this refusal because the weight was confirmed.");

        assertNotNull(response.disputeId());
        verify(requestContestRepository).save(any());
        verify(adminDisputeIngestService).ingestContestedRefusal(any(), any(), any(), any(), any(), any(), any(), any());
    }
}