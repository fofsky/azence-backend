package com.agencecolis.provider.service;

import com.agencecolis.media.service.MediaService;
import com.agencecolis.media.web.dto.PublicCoverPayload;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.IdentityEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Document;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.domain.ShopView;
import com.agencecolis.provider.domain.VerificationCase;
import com.agencecolis.provider.repo.DocumentRepository;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.repo.ShopViewRepository;
import com.agencecolis.provider.repo.VerificationCaseRepository;
import com.agencecolis.provider.web.dto.DocumentResponse;
import com.agencecolis.provider.web.dto.ProfileResponse;
import com.agencecolis.provider.web.dto.PublicCardResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final ProfileRepository profileRepository;
    private final VerificationCaseRepository verificationCaseRepository;
    private final DocumentRepository documentRepository;
    private final ShopViewRepository shopViewRepository;
    private final MediaService mediaService;

    @Transactional
    public void createFromRegistration(IdentityEvents.UserRegistered event) {
        if (profileRepository.existsByUserId(event.userId())) {
            return;
        }
        String displayName = event.commercialName() != null && !event.commercialName().isBlank()
                ? event.commercialName()
                : ((event.firstName() == null ? "" : event.firstName()) + " "
                + (event.lastName() == null ? "" : event.lastName())).trim();
        if (displayName.isBlank()) {
            displayName = event.email();
        }
        String kind = event.kind() == null ? "AGENCY" : event.kind().name();
        Profile profile = new Profile(UUID.randomUUID(), event.userId(), kind, displayName);
        profile.assignPhone(event.phone());
        profileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public ProfileResponse me(JwtPrincipal principal) {
        requireProvider(principal);
        return toProfileResponse(requireOwnProfile(principal.id()));
    }

    @Transactional
    public ProfileResponse update(JwtPrincipal principal, String displayName, String bio, String coverKey,
                                  String phone, boolean phonePublic, List<String> dropOffPoints,
                                  List<String> destinationCountries) {
        requireProvider(principal);
        Profile profile = requireOwnProfile(principal.id());
        profile.updateProfile(displayName, bio, coverKey, phone, phonePublic, dropOffPoints);
        if ("AGENCY".equalsIgnoreCase(profile.getKind()) && destinationCountries != null) {
            profile.replaceDestinationCountries(destinationCountries);
        }
        return toProfileResponse(profile);
    }

    @Transactional
    public DocumentResponse attachDocument(JwtPrincipal principal, String objectKey, String purpose) {
        requireProvider(principal);
        Profile profile = requireOwnProfile(principal.id());
        VerificationCase openCase = verificationCaseRepository
                .findFirstByProfileIdAndStatusOrderByIdDesc(profile.getId(), "pending")
                .orElseGet(() -> verificationCaseRepository.save(new VerificationCase(UUID.randomUUID(), profile.getId())));
        Document document = documentRepository.save(new Document(
                UUID.randomUUID(),
                openCase.getId(),
                objectKey,
                purpose
        ));
        profile.updateVerificationStatus("pending");
        return new DocumentResponse(document.getId(), document.getCaseId(), document.getObjectKey(), document.getPurpose());
    }

    @Transactional(readOnly = true)
    public Optional<PublicCoverPayload> publicCoverImage(UUID userId) {
        return profileRepository.findByUserId(userId)
                .flatMap(profile -> mediaService.readProviderCover(profile.getUserId(), profile.getCoverKey()));
    }

    @Transactional
    public PublicCardResponse publicCard(UUID userId, UUID viewerUserId) {
        Profile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Provider not found."));
        if ("AGENCY".equals(profile.getKind()) && (viewerUserId == null || !viewerUserId.equals(profile.getUserId()))) {
            shopViewRepository.save(new ShopView(UUID.randomUUID(), profile.getId(), Instant.now()));
        }
        String coverUrl = mediaService.providerCoverUrl(profile.getUserId(), profile.getCoverKey()).orElse(null);
        return new PublicCardResponse(
                profile.getUserId(),
                profile.getKind(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getCoverKey(),
                profile.getVerificationStatus(),
                profile.getRating(),
                profile.getReviewCount(),
                profile.getCompletedDeliveries(),
                profile.isPhonePublic() ? profile.getPhone() : null,
                List.copyOf(profile.getDropOffPoints()),
                formatPublicAddress(profile.getDropOffPoints()),
                coverUrl
        );
    }

    private static String formatPublicAddress(java.util.List<String> points) {
        if (points == null || points.isEmpty()) {
            return null;
        }
        String joined = points.stream()
                .map(point -> point == null ? "" : point.trim())
                .filter(point -> !point.isEmpty())
                .distinct()
                .collect(Collectors.joining(" · "));
        return joined.isEmpty() ? null : joined;
    }

    Profile requireOwnProfile(UUID userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Provider profile not found."));
    }

    private static void requireProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
    }

    private static ProfileResponse toProfileResponse(Profile profile) {
        return new ProfileResponse(
                profile.getId(),
                profile.getUserId(),
                profile.getKind(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getCoverKey(),
                profile.getVerificationStatus(),
                profile.getRating(),
                profile.getReviewCount(),
                profile.getCompletedDeliveries(),
                profile.getPhone(),
                profile.isPhonePublic(),
                List.copyOf(profile.getDropOffPoints()),
                List.copyOf(profile.getDestinationCountries())
        );
    }
}
