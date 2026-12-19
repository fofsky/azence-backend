package com.agencecolis.provider;

import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ProviderNames {

    private final ProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public Map<UUID, String> namesByUserId(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return profileRepository.findByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(profile -> profile.getUserId(), profile -> profile.getDisplayName(), (left, right) -> left));
    }
}
