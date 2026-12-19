package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.AdminTrustedDevice;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.repo.AdminTrustedDeviceRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Une confirmation TOTP débloque les écritures d’argent sur cet appareil
 * jusqu’à la prochaine connexion ou déconnexion.
 */
@Service
@RequiredArgsConstructor
public class MoneyStepUpService {

    public static final String REQUIRED = "Money confirmation required.";
    public static final String TOTP_DISABLED = "Two-factor authentication is not enabled.";
    public static final String DEVICE_REQUIRED = "Device id is required.";

    private final AdminTrustedDeviceRepository trustedDevices;
    private final CredentialRepository credentialRepository;
    private final TotpService totpService;

    @Transactional(readOnly = true)
    public Status status(JwtPrincipal principal) {
        return status(principal, AdminDevice.current());
    }

    @Transactional(readOnly = true)
    public Status status(JwtPrincipal principal, String rawDeviceId) {
        requireAdmin(principal);
        boolean totpEnabled = credential(principal.id()).isTotpEnabled();
        return new Status(totpEnabled && confirmed(principal.id(), rawDeviceId), totpEnabled);
    }

    @Transactional
    public void confirm(JwtPrincipal principal, String code) {
        confirm(principal, code, AdminDevice.current());
    }

    @Transactional
    public void confirm(JwtPrincipal principal, String code, String rawDeviceId) {
        requireAdmin(principal);
        String deviceId = requireDeviceId(rawDeviceId);
        Credential credential = credential(principal.id());
        if (!credential.isTotpEnabled()) {
            throw new BadRequestException(TOTP_DISABLED);
        }
        if (!totpService.verify(credential.getTotpSecret(), code)) {
            throw new BadRequestException("Invalid authentication code.");
        }
        AdminTrustedDevice.Key key = new AdminTrustedDevice.Key(principal.id(), deviceId);
        AdminTrustedDevice device = trustedDevices.findById(key)
                .orElseGet(() -> trustedDevices.save(new AdminTrustedDevice(principal.id(), deviceId)));
        device.confirmMoney(Instant.now());
    }

    public void require(JwtPrincipal principal) {
        require(principal, AdminDevice.current());
    }

    @Transactional(readOnly = true)
    public void require(JwtPrincipal principal, String rawDeviceId) {
        requireAdmin(principal);
        String deviceId = requireDeviceId(rawDeviceId);
        Credential credential = credential(principal.id());
        if (!credential.isTotpEnabled()) {
            throw new ForbiddenException(TOTP_DISABLED);
        }
        if (!confirmed(principal.id(), deviceId)) {
            throw new ForbiddenException(REQUIRED);
        }
    }

    private boolean confirmed(UUID userId, String rawDeviceId) {
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            return false;
        }
        return trustedDevices.findById(new AdminTrustedDevice.Key(userId, deviceId))
                .map(device -> device.getMoneyConfirmedAt() != null)
                .orElse(false);
    }

    private Credential credential(UUID userId) {
        return credentialRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
    }

    private static String requireDeviceId(String rawDeviceId) {
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            throw new BadRequestException(DEVICE_REQUIRED);
        }
        return deviceId;
    }

    private static void requireAdmin(JwtPrincipal principal) {
        if (principal.role() != Role.ADMIN) {
            throw new ForbiddenException("Admin role required.");
        }
    }

    public record Status(boolean confirmed, boolean totpEnabled) {
    }
}
