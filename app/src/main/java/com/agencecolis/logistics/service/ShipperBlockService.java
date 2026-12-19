package com.agencecolis.logistics.service;

import com.agencecolis.logistics.domain.ShipperBlockedProvider;
import com.agencecolis.logistics.repo.ShipperBlockedProviderRepository;
import com.agencecolis.logistics.web.dto.BlockedProviderResponse;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShipperBlockService {

    private final ShipperBlockedProviderRepository blockedProviderRepository;
    private final ProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public List<BlockedProviderResponse> list(JwtPrincipal principal) {
        requireShipper(principal);
        return blockedProviderRepository.findByShipperUserIdOrderByCreatedAtDesc(principal.id()).stream()
                .map(row -> {
                    Profile profile = profileRepository.findById(row.getProviderProfileId())
                            .orElse(null);
                    if (profile == null) {
                        return new BlockedProviderResponse(row.getProviderProfileId(), row.getProviderProfileId(), "", row.getCreatedAt());
                    }
                    return new BlockedProviderResponse(
                            profile.getUserId(),
                            profile.getId(),
                            profile.getDisplayName(),
                            row.getCreatedAt()
                    );
                })
                .toList();
    }

    @Transactional
    public void block(JwtPrincipal principal, UUID providerUserId) {
        requireShipper(principal);
        Profile profile = profileRepository.findByUserId(providerUserId)
                .orElseThrow(() -> new NotFoundException("Provider not found."));
        if (blockedProviderRepository.existsByShipperUserIdAndProviderProfileId(principal.id(), profile.getId())) {
            return;
        }
        blockedProviderRepository.save(new ShipperBlockedProvider(principal.id(), profile.getId(), Instant.now()));
    }

    @Transactional
    public void unblock(JwtPrincipal principal, UUID providerUserId) {
        requireShipper(principal);
        Profile profile = profileRepository.findByUserId(providerUserId)
                .orElseThrow(() -> new NotFoundException("Provider not found."));
        blockedProviderRepository.deleteById(new ShipperBlockedProvider.Key(principal.id(), profile.getId()));
    }

    @Transactional(readOnly = true)
    public List<UUID> blockedProviderUserIds(UUID shipperUserId) {
        if (shipperUserId == null) {
            return List.of();
        }
        return blockedProviderRepository.findByShipperUserIdOrderByCreatedAtDesc(shipperUserId).stream()
                .map(row -> profileRepository.findById(row.getProviderProfileId()).map(Profile::getUserId).orElse(null))
                .filter(id -> id != null)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(UUID shipperUserId, UUID providerProfileId) {
        return shipperUserId != null
                && blockedProviderRepository.existsByShipperUserIdAndProviderProfileId(shipperUserId, providerProfileId);
    }

    private static void requireShipper(JwtPrincipal principal) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
    }
}