package com.agencecolis.identity.service;

import com.agencecolis.identity.AccountLabels;
import com.agencecolis.identity.AgencyNames;
import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountLabelLookup implements AccountLabels {

    private final UserRepository userRepository;
    private final AgencyTravelerRepository travelerRepository;
    private final AgencyNames agencyNames;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> labelsById(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, User> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, user -> user));
        Map<UUID, String> travelerNames = travelerRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(AgencyTraveler::getId, AgencyTraveler::getFullName));
        Map<UUID, String> labels = new HashMap<>();
        for (UUID id : userIds) {
            String label = label(users.get(id), travelerNames.get(id), id);
            if (label != null) {
                labels.put(id, label);
            }
        }
        return labels;
    }

    private String label(User user, String travelerName, UUID id) {
        if (travelerName != null && !travelerName.isBlank()) {
            return travelerName.trim();
        }
        if (user != null && user.getDisplayName() != null && !user.getDisplayName().isBlank()) {
            return user.getDisplayName().trim();
        }
        if (user != null && user.getRole() == Role.PROVIDER) {
            String agency = agencyNames.displayName(id);
            if (agency != null && !agency.isBlank() && !"Agence".equals(agency)) {
                return agency.trim();
            }
        }
        if (user != null && user.getEmail() != null && !user.getEmail().isBlank()) {
            return user.getEmail().trim();
        }
        return null;
    }
}
