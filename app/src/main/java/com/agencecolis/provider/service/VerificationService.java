package com.agencecolis.provider.service;

import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.messaging.ProviderEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.domain.VerificationCase;
import com.agencecolis.provider.messaging.ProviderEventPublisher;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.repo.VerificationCaseRepository;
import com.agencecolis.provider.web.dto.VerificationDecisionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VerificationService {

    private static final Set<String> ALLOWED = Set.of("approved", "rejected");

    private final VerificationCaseRepository verificationCaseRepository;
    private final ProfileRepository profileRepository;
    private final ProviderEventPublisher eventPublisher;

    @Transactional
    public VerificationDecisionResponse decide(JwtPrincipal principal, UUID caseId, String status, String rejectionReason) {
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED.contains(normalized)) {
            throw new BadRequestException("Status must be approved or rejected.");
        }
        if ("rejected".equals(normalized) && (rejectionReason == null || rejectionReason.isBlank())) {
            throw new BadRequestException("Rejection reason is required.");
        }

        VerificationCase verificationCase = verificationCaseRepository.findById(caseId)
                .orElseThrow(() -> new NotFoundException("Verification case not found."));
        if (!"pending".equalsIgnoreCase(verificationCase.getStatus())) {
            throw new BadRequestException("Verification case is already decided.");
        }

        Profile profile = profileRepository.findById(verificationCase.getProfileId())
                .orElseThrow(() -> new NotFoundException("Provider profile not found."));

        verificationCase.decide(normalized, "rejected".equals(normalized) ? rejectionReason : null);
        String profileStatus = "approved".equals(normalized) ? "verified" : "rejected";
        profile.updateVerificationStatus(profileStatus);

        eventPublisher.verificationUpdated(new ProviderEvents.VerificationUpdated(
                profile.getUserId(),
                profile.getId(),
                verificationCase.getId(),
                profileStatus
        ));

        return new VerificationDecisionResponse(
                verificationCase.getId(),
                profile.getId(),
                profile.getUserId(),
                verificationCase.getStatus(),
                verificationCase.getRejectionReason()
        );
    }
}
