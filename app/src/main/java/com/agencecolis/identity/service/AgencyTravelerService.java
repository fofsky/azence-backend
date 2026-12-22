package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.messaging.IdentityEventPublisher;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.IdentityEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgencyTravelerService {

    private static final String PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private final SecureRandom random = new SecureRandom();

    private final AgencyTravelerRepository travelerRepository;
    private final UserRepository userRepository;
    private final CredentialRepository credentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final IdentityEventPublisher eventPublisher;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public TravelerResponse present(UUID id) {
        AgencyTraveler traveler = travelerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Traveler not found."));
        return toResponse(traveler);
    }

    @Transactional(readOnly = true)
    public List<TravelerResponse> list(JwtPrincipal principal) {
        requireAgency(principal);
        return travelerRepository.findByAgencyIdOrderByCreatedAtDesc(principal.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CreatedTraveler create(JwtPrincipal principal, TravelerWrite request) {
        requireAgency(principal);
        requireWrite(request);
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered.");
        }
        String fullName = request.fullName().trim();
        String login = uniqueLogin(fullName);
        String password = randomPassword();
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        userRepository.save(new User(
                userId,
                email,
                Role.TRAVELER,
                null,
                null,
                request.phone().trim(),
                now
        ));
        credentialRepository.save(new Credential(userId, passwordEncoder.encode(password)));
        AgencyTraveler traveler = travelerRepository.save(new AgencyTraveler(
                userId,
                principal.id(),
                fullName,
                login,
                request.idDocumentNumber(),
                request.defaultDestinationCountry().trim(),
                request.canConfirmHandover() == null || request.canConfirmHandover(),
                now
        ));
        NameParts name = splitName(fullName);
        UUID credentialEventId = UUID.randomUUID();
        eventPublisher.userRegistered(new IdentityEvents.UserRegistered(
                userId,
                email,
                Role.TRAVELER,
                null,
                name.first(),
                name.last(),
                fullName,
                request.phone().trim(),
                login,
                password,
                credentialEventId,
                principal.id()
        ));
        return new CreatedTraveler(toResponse(traveler), login, password);
    }

    @Transactional
    public TravelerResponse update(JwtPrincipal principal, UUID id, TravelerWrite request) {
        requireWrite(request);
        AgencyTraveler traveler = owned(principal, id);
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findById(id).orElseThrow(() -> new NotFoundException("Traveler not found."));
        if (!user.getEmail().equalsIgnoreCase(email) && userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered.");
        }
        traveler.updateProfile(
                request.fullName().trim(),
                request.idDocumentNumber(),
                request.defaultDestinationCountry().trim()
        );
        user.changeContact(email, request.phone().trim());
        return toResponse(traveler);
    }

    @Transactional
    public GeneratedPassword resetPassword(JwtPrincipal principal, UUID id) {
        owned(principal, id);
        Credential credential = credentialRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Traveler not found."));
        String password = randomPassword();
        credential.setPasswordHash(passwordEncoder.encode(password));
        refreshTokenService.revokeAllForUser(id);
        return new GeneratedPassword(password);
    }

    @Transactional
    public TravelerResponse setMobileAccess(JwtPrincipal principal, UUID id, boolean enabled) {
        AgencyTraveler traveler = owned(principal, id);
        traveler.setMobileAccess(enabled);
        if (!enabled) {
            refreshTokenService.revokeAllForUser(id);
        }
        return toResponse(traveler);
    }

    @Transactional
    public TravelerResponse setHandoverPermission(JwtPrincipal principal, UUID id, boolean enabled) {
        AgencyTraveler traveler = owned(principal, id);
        try {
            traveler.setHandoverPermission(enabled);
        } catch (IllegalStateException ex) {
            throw new BadRequestException("Handover permission unavailable.");
        }
        return toResponse(traveler);
    }

    @Transactional
    public TravelerResponse setSuspended(JwtPrincipal principal, UUID id, boolean suspended) {
        AgencyTraveler traveler = owned(principal, id);
        traveler.setSuspended(suspended);
        if (suspended) {
            refreshTokenService.revokeAllForUser(id);
        }
        return toResponse(traveler);
    }

    @Transactional
    public TravelerResponse setBadgePhoto(JwtPrincipal principal, UUID id, String photoKey) {
        AgencyTraveler traveler = owned(principal, id);
        String key = photoKey == null || photoKey.isBlank() ? null : photoKey.trim();
        if (key != null && key.length() > 64) {
            throw new BadRequestException("Badge photo key is too long.");
        }
        traveler.setBadgePhotoKey(key);
        return toResponse(traveler);
    }

    @Transactional
    public void delete(JwtPrincipal principal, UUID id) {
        owned(principal, id);
        refreshTokenService.revokeAllForUser(id);
        travelerRepository.deleteById(id);
        credentialRepository.deleteById(id);
        userRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public void assertMobileLoginAllowed(UUID userId) {
        travelerRepository.findById(userId).ifPresent(traveler -> {
            if (!traveler.allowsMobileLogin()) {
                throw new ForbiddenException("Mobile access disabled.");
            }
        });
    }

    private AgencyTraveler owned(JwtPrincipal principal, UUID id) {
        requireAgency(principal);
        AgencyTraveler traveler = travelerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Traveler not found."));
        if (!traveler.getAgencyId().equals(principal.id())) {
            throw new ForbiddenException("Traveler not found.");
        }
        return traveler;
    }

    private static void requireAgency(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER || principal.kind() != ProviderKind.AGENCY) {
            throw new ForbiddenException("Agency account required.");
        }
    }

    private static void requireWrite(TravelerWrite request) {
        if (request == null
                || request.fullName() == null || request.fullName().isBlank()
                || request.email() == null || request.email().isBlank()
                || request.phone() == null || request.phone().isBlank()
                || request.defaultDestinationCountry() == null || request.defaultDestinationCountry().isBlank()) {
            throw new BadRequestException("Traveler profile is incomplete.");
        }
    }

    private String uniqueLogin(String fullName) {
        String base = nameLogin(fullName);
        for (int shift = 0; shift < base.length(); shift++) {
            String login = shift == 0
                    ? base
                    : base.substring(shift) + base.substring(0, shift);
            if (!travelerRepository.existsByLoginIgnoreCase(login)) {
                return login;
            }
        }
        throw new ConflictException("Could not assign a login.");
    }

    /** Nom de famille puis prénom. En cas de doublon, les lettres sont décalées. */
    private static String nameLogin(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        String prenom = parts.length == 0 ? "" : letters(parts[0]);
        String nom = parts.length <= 1 ? "" : letters(parts[parts.length - 1]);
        String combined = nom + prenom;
        if (combined.isBlank()) {
            combined = prenom.isBlank() ? "voyageur" : prenom;
        }
        return combined.length() > 80 ? combined.substring(0, 80) : combined;
    }

    private static String letters(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]", "");
    }

    private String randomPassword() {
        StringBuilder out = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            out.append(PASSWORD_ALPHABET.charAt(random.nextInt(PASSWORD_ALPHABET.length())));
        }
        return out.toString();
    }

    private TravelerResponse toResponse(AgencyTraveler traveler) {
        User user = userRepository.findById(traveler.getId())
                .orElseThrow(() -> new NotFoundException("Traveler not found."));
        return new TravelerResponse(
                traveler.getId(),
                traveler.getFullName(),
                traveler.getLogin(),
                user.getEmail(),
                user.getPhone() == null ? "" : user.getPhone(),
                maskDocument(traveler.getIdDocumentNumber()),
                traveler.getDestinationCountry(),
                traveler.getActiveTripBarcode(),
                traveler.getStatus(),
                traveler.isMobileAccessEnabled(),
                traveler.isCanConfirmHandover(),
                traveler.getBadgePhotoKey(),
                traveler.getCreatedAt()
        );
    }

    private static String maskDocument(String document) {
        if (document == null || document.isBlank()) {
            return "Non renseigné";
        }
        String trimmed = document.trim();
        if (trimmed.length() <= 4) {
            return "••••";
        }
        return "P••••" + trimmed.substring(trimmed.length() - 4);
    }

    private static NameParts splitName(String fullName) {
        String[] parts = fullName.trim().split("\\s+", 2);
        String first = parts[0];
        String last = parts.length > 1 ? parts[1] : first;
        return new NameParts(first, last);
    }

    private record NameParts(String first, String last) {
    }

    public record TravelerWrite(
            String fullName,
            String email,
            String phone,
            String idDocumentNumber,
            String defaultDestinationCountry,
            Boolean canConfirmHandover
    ) {
    }

    public record TravelerResponse(
            UUID id,
            String fullName,
            String login,
            String email,
            String phone,
            String idDocumentNumber,
            String defaultDestinationCountry,
            String activeTripBarcode,
            String status,
            boolean mobileAccessEnabled,
            boolean canConfirmHandover,
            String badgePhotoKey,
            Instant createdAt
    ) {
    }

    public record BadgePhotoRequest(String photoKey) {
    }

    public record CreatedTraveler(TravelerResponse traveler, String generatedLogin, String generatedPassword) {
    }

    public record GeneratedPassword(String generatedPassword) {
    }

    public record EnabledRequest(boolean enabled) {
    }

    public record SuspendedRequest(boolean suspended) {
    }
}
