package com.agencecolis.identity.service;

import com.agencecolis.identity.ShipperNames;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShipperNameLookup implements ShipperNames {

    private final ShipperProfileRepository shipperProfileRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> namesById(Collection<UUID> shipperIds) {
        if (shipperIds == null || shipperIds.isEmpty()) {
            return Map.of();
        }
        return shipperProfileRepository.findAllById(shipperIds).stream()
                .collect(Collectors.toMap(ShipperProfile::getUserId, ShipperNameLookup::displayName));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> phonesById(Collection<UUID> shipperIds) {
        if (shipperIds == null || shipperIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(shipperIds).stream()
                .filter(user -> user.getPhone() != null && !user.getPhone().isBlank())
                .collect(Collectors.toMap(User::getId, User::getPhone));
    }

    private static String displayName(ShipperProfile profile) {
        return (profile.getFirstName() + " " + profile.getLastName()).trim();
    }
}
