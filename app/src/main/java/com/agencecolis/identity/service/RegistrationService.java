package com.agencecolis.identity.service;

import com.agencecolis.identity.web.dto.RegisterProviderRequest;
import com.agencecolis.identity.web.dto.RegisterShipperRequest;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.messaging.IdentityEventPublisher;
import com.agencecolis.platform.messaging.IdentityEvents;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final UserRepository userRepository;
    private final CredentialRepository credentialRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final IdentityEventPublisher eventPublisher;

    @Transactional
    public User registerShipper(RegisterShipperRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email);
        UUID userId = UUID.randomUUID();
        User user = new User(
                userId,
                email,
                Role.SHIPPER,
                null,
                request.phoneCountryIso().toUpperCase(),
                request.phone(),
                Instant.now()
        );
        userRepository.save(user);
        credentialRepository.save(new Credential(userId, passwordEncoder.encode(request.password())));
        shipperProfileRepository.save(new ShipperProfile(
                userId,
                request.firstName(),
                request.lastName(),
                null,
                false,
                null
        ));
        eventPublisher.userRegistered(new IdentityEvents.UserRegistered(
                userId, email, Role.SHIPPER, null, request.firstName(), request.lastName(), null, request.phone(),
                null, null, null, null
        ));
        return user;
    }

    @Transactional
    public User registerProvider(RegisterProviderRequest request) {
        String email = normalizeEmail(request.email());
        ensureEmailAvailable(email);
        UUID userId = UUID.randomUUID();
        User user = new User(
                userId,
                email,
                Role.PROVIDER,
                request.kind(),
                null,
                request.phone().trim(),
                Instant.now()
        );
        userRepository.save(user);
        credentialRepository.save(new Credential(userId, passwordEncoder.encode(request.password())));
        eventPublisher.userRegistered(new IdentityEvents.UserRegistered(
                userId,
                email,
                Role.PROVIDER,
                request.kind(),
                request.firstName(),
                request.lastName(),
                request.commercialName(),
                request.phone().trim(),
                null,
                null,
                null,
                null
        ));
        return user;
    }

    private void ensureEmailAvailable(String email) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered.");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
