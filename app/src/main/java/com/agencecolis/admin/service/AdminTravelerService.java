package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.web.dto.AdminTravelerResponse;
import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.service.AgencyTravelerService;
import com.agencecolis.identity.service.AgencyTravelerService.TravelerResponse;
import com.agencecolis.media.service.MediaService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.ProviderNames;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminTravelerService {

    private final AdminAccess adminAccess;
    private final AgencyTravelerService travelers;
    private final AgencyTravelerRepository travelerRepository;
    private final ProviderNames providerNames;
    private final MediaService mediaService;

    @Transactional(readOnly = true)
    public AdminTravelerResponse get(JwtPrincipal principal, UUID id) {
        adminAccess.require(principal, AdminPermission.USERS_READ);
        return toResponse(load(id));
    }

    @Transactional
    public AdminTravelerResponse setBadgePhoto(JwtPrincipal principal, UUID id, String photoKey) {
        adminAccess.require(principal, AdminPermission.USERS_UPDATE);
        AgencyTraveler stored = load(id);
        String key = photoKey == null || photoKey.isBlank() ? null : photoKey.trim();
        if (key != null && key.length() > 64) {
            throw new BadRequestException("Badge photo key is too long.");
        }
        stored.setBadgePhotoKey(key);
        return toResponse(stored);
    }

    private AgencyTraveler load(UUID id) {
        return travelerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Traveler not found."));
    }

    private AdminTravelerResponse toResponse(AgencyTraveler stored) {
        TravelerResponse traveler = travelers.present(stored.getId());
        String agencyName = providerNames.namesByUserId(List.of(stored.getAgencyId()))
                .getOrDefault(stored.getAgencyId(), "");
        return new AdminTravelerResponse(
                traveler.id(),
                traveler.fullName(),
                traveler.login(),
                traveler.email(),
                traveler.phone(),
                traveler.idDocumentNumber(),
                traveler.defaultDestinationCountry(),
                traveler.activeTripBarcode(),
                traveler.status(),
                traveler.mobileAccessEnabled(),
                traveler.canConfirmHandover(),
                badgeUrl(traveler.badgePhotoKey()),
                traveler.createdAt(),
                stored.getAgencyId(),
                agencyName
        );
    }

    private String badgeUrl(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return mediaService.completedFileUrl(UUID.fromString(key.trim())).orElse(null);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
