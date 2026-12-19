package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountStatusService {

    public static final String ACTIVE = "active";
    public static final String SUSPENDED = "suspended";
    public static final String LOCKED = "locked";

    private final UserRepository userRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final ProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public ResolvedAccountStatus resolve(JwtPrincipal principal) {
        return userRepository.findById(principal.id())
                .map(this::resolve)
                .orElse(new ResolvedAccountStatus(ACTIVE, null));
    }

    @Transactional(readOnly = true)
    public ResolvedAccountStatus resolve(User user) {
        ShipperProfile shipper = user.getRole() == Role.SHIPPER
                ? shipperProfileRepository.findById(user.getId()).orElse(null)
                : null;
        Profile provider = user.getRole() == Role.PROVIDER
                ? profileRepository.findByUserId(user.getId()).orElse(null)
                : null;
        return resolveFromParts(user.getAuthStatus(), shipper, provider);
    }

    /** @param storedAuthStatus valeur {@code identity.users.auth_status} */
    @Transactional(readOnly = true)
    public ResolvedAccountStatus resolveFromParts(String storedAuthStatus, ShipperProfile shipper, Profile provider) {
        if (storedAuthStatus != null && LOCKED.equalsIgnoreCase(storedAuthStatus.trim())) {
            return new ResolvedAccountStatus(LOCKED, null);
        }
        boolean profileSuspended = shipper != null && shipper.isSuspended()
                || provider != null && provider.isSuspended();
        if (profileSuspended || (storedAuthStatus != null && SUSPENDED.equalsIgnoreCase(storedAuthStatus.trim()))) {
            String reason = firstNonBlank(
                    shipper != null ? shipper.getSuspensionReason() : null,
                    provider != null ? provider.getSuspensionReason() : null
            );
            return new ResolvedAccountStatus(SUSPENDED, defaultSuspensionMessage(reason));
        }
        return new ResolvedAccountStatus(ACTIVE, null);
    }

    @Transactional(readOnly = true)
    public ResolvedAccountStatus resolve(User user, ShipperProfile shipper, Profile provider) {
        return resolveFromParts(user.getAuthStatus(), shipper, provider);
    }

    public boolean loginAllowed(ResolvedAccountStatus status) {
        return status != null && !LOCKED.equals(status.status());
    }

    private static String defaultSuspensionMessage(String reason) {
        if (reason != null && !reason.isBlank()) {
            return reason.trim();
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    public record ResolvedAccountStatus(String status, String suspensionMessage) {
        public boolean suspended() {
            return SUSPENDED.equalsIgnoreCase(status == null ? "" : status);
        }
    }
}