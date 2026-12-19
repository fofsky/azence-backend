package com.agencecolis.identity;

import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.OtpChallenge;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.OtpChallengeRepository;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.service.PasswordResetService;
import com.agencecolis.identity.service.RefreshTokenService;
import com.agencecolis.identity.service.RegistrationService;
import com.agencecolis.identity.web.dto.OtpRequest;
import com.agencecolis.identity.web.dto.RegisterProviderRequest;
import com.agencecolis.identity.web.dto.RegisterShipperRequest;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AccountDirectory {

    private final UserRepository userRepository;
    private final CredentialRepository credentialRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final OtpChallengeRepository otpChallengeRepository;
    private final RegistrationService registrationService;
    private final PasswordResetService passwordResetService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional(readOnly = true)
    public List<Account> list() {
        return assemble(userRepository.findAll());
    }

    @Transactional(readOnly = true)
    public Account require(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        return assemble(List.of(user)).getFirst();
    }

    @Transactional
    public Account create(String kind, String displayName, String email) {
        String normalizedKind = kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT);
        String name = displayName == null ? "" : displayName.trim();
        if (name.length() < 2) {
            throw new BadRequestException("Display name is too short.");
        }
        String[] parts = splitName(name);
        String password = randomPassword();
        User user = switch (normalizedKind) {
            case "shipper" -> registrationService.registerShipper(new RegisterShipperRequest(
                    parts[0], parts[1], email, "US", "0000000000", password
            ));
            case "agency" -> registrationService.registerProvider(new RegisterProviderRequest(
                    ProviderKind.AGENCY, parts[0], parts[1], name, "0000000000", email, password
            ));
            case "traveler" -> throw new BadRequestException(
                    "Les voyageurs se créent depuis le compte agence, pas depuis la console.");
            default -> throw new BadRequestException("Unknown account kind.");
        };
        passwordResetService.requestOtp(new OtpRequest(user.getEmail()));
        return require(user.getId());
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        Credential credential = credentialRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, credential.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect.");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72) {
            throw new BadRequestException("Password must be between 8 and 72 characters.");
        }
        if (passwordEncoder.matches(newPassword, credential.getPasswordHash())) {
            throw new BadRequestException("Choose a different password.");
        }
        credential.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenService.revokeAllForUser(userId);
    }

    @Transactional
    public void requestReset(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        passwordResetService.requestOtp(new OtpRequest(user.getEmail()));
    }

    private List<Account> assemble(List<User> users) {
        Map<UUID, ShipperProfile> shippers = shipperProfileRepository.findAll().stream()
                .collect(Collectors.toMap(ShipperProfile::getUserId, Function.identity()));
        Map<UUID, Credential> credentials = credentialRepository.findAll().stream()
                .collect(Collectors.toMap(Credential::getUserId, Function.identity(), (left, right) -> left));
        Instant now = Instant.now();
        Set<UUID> pendingReset = otpChallengeRepository.findByConsumedAtIsNull().stream()
                .filter(challenge -> challenge.getExpiresAt() != null && challenge.getExpiresAt().isAfter(now))
                .map(OtpChallenge::getUserId)
                .collect(Collectors.toSet());
        return users.stream()
                .map(user -> toAccount(
                        user,
                        shippers.get(user.getId()),
                        credentials.get(user.getId()),
                        pendingReset.contains(user.getId())
                ))
                .sorted(Comparator.comparing(Account::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static Account toAccount(
            User user,
            ShipperProfile shipper,
            Credential credential,
            boolean resetPending
    ) {
        boolean profileSuspended = shipper != null && shipper.isSuspended();
        String authStatus = authStatus(user.getAuthStatus(), profileSuspended);
        String displayName = displayName(user, shipper);
        return new Account(
                user.getId(),
                user.getEmail(),
                displayName,
                user.getRole().name(),
                linkedLabel(user),
                authStatus,
                "active".equals(authStatus),
                false,
                credential != null && credential.isTotpEnabled(),
                resetPending,
                user.getLastLoginAt(),
                user.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate(),
                user.isSuperAdmin()
        );
    }

    private static String authStatus(String stored, boolean profileSuspended) {
        if (stored != null && stored.equalsIgnoreCase("locked")) {
            return "locked";
        }
        if (profileSuspended || (stored != null && stored.equalsIgnoreCase("suspended"))) {
            return "suspended";
        }
        return "active";
    }

    private static String linkedLabel(User user) {
        if (user.getRole() == Role.ADMIN) {
            return "Administrateur";
        }
        if (user.getRole() == Role.SHIPPER) {
            return "Expéditeur";
        }
        if (user.getRole() == Role.TRAVELER) {
            return "Voyageur agence";
        }
        if (user.getProviderKind() == ProviderKind.TRAVELER) {
            return "Voyageur pro";
        }
        return "Agence";
    }

    private static String displayName(User user, ShipperProfile shipper) {
        if (user.getDisplayName() != null && !user.getDisplayName().isBlank()) {
            return user.getDisplayName().trim();
        }
        if (shipper != null) {
            String name = (shipper.getFirstName() + " " + shipper.getLastName()).trim();
            if (!name.isBlank()) {
                return name;
            }
        }
        String email = user.getEmail();
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : email;
    }

    private static String[] splitName(String name) {
        int space = name.indexOf(' ');
        if (space < 2 || space >= name.length() - 1) {
            return new String[] {name, name};
        }
        return new String[] {name.substring(0, space).trim(), name.substring(space + 1).trim()};
    }

    private String randomPassword() {
        byte[] bytes = new byte[18];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record Account(
            UUID id,
            String email,
            String displayName,
            String role,
            String linkedLabel,
            String authStatus,
            boolean loginEnabled,
            boolean emailVerified,
            boolean twoFactorEnabled,
            boolean mustResetPassword,
            Instant lastLoginAt,
            LocalDate createdAt,
            boolean superAdmin
    ) {
    }
}
