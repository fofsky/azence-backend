package com.agencecolis.identity.service;

import com.agencecolis.identity.TravelerNames;
import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TravelerNameLookup implements TravelerNames {

    private final AgencyTravelerRepository travelerRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> namesById(Collection<UUID> travelerIds) {
        if (travelerIds == null || travelerIds.isEmpty()) {
            return Map.of();
        }
        return travelerRepository.findAllById(travelerIds).stream()
                .collect(Collectors.toMap(AgencyTraveler::getId, AgencyTraveler::getFullName));
    }
}
