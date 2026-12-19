package com.agencecolis.logistics.service;

import com.agencecolis.admin.service.AdminDisputeIngestService;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.RequestContest;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.RequestContestRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.logistics.web.dto.ContestRefusalResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RequestContestService {

    private final ParcelRequestRepository parcelRequestRepository;
    private final TripRepository tripRepository;
    private final RequestContestRepository requestContestRepository;
    private final AdminDisputeIngestService adminDisputeIngestService;

    @Transactional
    public ContestRefusalResponse contest(JwtPrincipal principal, UUID requestId, String explanation) {
        requireShipper(principal);
        ParcelRequest request = parcelRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request not found."));
        if (!request.getShipperId().equals(principal.id())) {
            throw new ForbiddenException("Only the shipper can contest this refusal.");
        }
        if (!"refused".equalsIgnoreCase(request.getStatus())) {
            throw new BadRequestException("Only a refused request can be contested.");
        }
        if (requestContestRepository.findByRequestId(requestId).isPresent()) {
            throw new BadRequestException("This refusal was already contested.");
        }
        String text = cleanExplanation(explanation);
        Trip trip = tripRepository.findById(request.getTripId())
                .orElseThrow(() -> new NotFoundException("Trip not found."));
        Instant now = Instant.now();
        UUID disputeId = UUID.randomUUID();
        RequestContest contest = new RequestContest(disputeId, requestId, request.getShipperId(), text, now);
        requestContestRepository.save(contest);
        adminDisputeIngestService.ingestContestedRefusal(
                disputeId,
                requestId,
                request.getShipperId(),
                trip.getProviderId(),
                tripLabel(trip),
                request.getRefusalReason(),
                text,
                now
        );
        return new ContestRefusalResponse(disputeId, "open");
    }

    private static void requireShipper(JwtPrincipal principal) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
    }

    private static String tripLabel(Trip trip) {
        return trip.getDepartureCity() + " → " + trip.getDestinationCity();
    }

    private static String cleanExplanation(String explanation) {
        String text = explanation == null ? "" : explanation.trim();
        if (text.length() < 10 || text.length() > 2000) {
            throw new BadRequestException("Explanation must be between 10 and 2000 characters.");
        }
        return text;
    }
}