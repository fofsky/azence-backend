package com.agencecolis.identity;

import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ProviderDirectory {

    private final UserRepository userRepository;
    private final AgencyTravelerRepository travelerRepository;

    @Transactional(readOnly = true)
    public Map<UUID, Account> byUserId() {
        Map<UUID, AgencyTraveler> travelers = travelerRepository.findAll().stream()
                .collect(Collectors.toMap(AgencyTraveler::getId, Function.identity(), (left, right) -> left));
        return userRepository.findByRole(Role.PROVIDER).stream()
                .collect(Collectors.toMap(User::getId, user -> toAccount(user, travelers.get(user.getId()))));
    }

    private static Account toAccount(User user, AgencyTraveler traveler) {
        return new Account(
                user.getId(),
                user.getEmail(),
                user.getPhone(),
                user.getPhoneCountryIso(),
                user.getProviderKind(),
                traveler == null ? null : traveler.getFullName(),
                traveler == null ? null : traveler.getDestinationCountry()
        );
    }

    public record Account(
            UUID userId,
            String email,
            String phone,
            String phoneCountryIso,
            ProviderKind kind,
            String fullName,
            String destinationCountry
    ) {
    }
}
