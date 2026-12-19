package com.agencecolis.provider.service;

import com.agencecolis.identity.AgencyNames;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgencyNameLookup implements AgencyNames {

    private final ProfileRepository profiles;

    @Override
    @Transactional(readOnly = true)
    public String displayName(UUID providerUserId) {
        return profiles.findByUserId(providerUserId)
                .map(profile -> profile.getDisplayName())
                .orElse("Agence");
    }
}
