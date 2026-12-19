package com.agencecolis.provider;

import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ProviderAccess {

    private final ProfileRepository profileRepository;

    @Transactional
    public void setSuspended(UUID userId, boolean suspended, String reason) {
        Profile profile = profileRepository.findByUserId(userId).orElse(null);
        if (profile == null) {
            return;
        }
        if (suspended) {
            profile.suspend(reason == null || reason.isBlank() ? "Suspendu depuis la console." : reason.trim());
        } else {
            profile.reactivate();
        }
    }
}
