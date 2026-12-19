package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.AdminTrustedDevice;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.repo.AdminTrustedDeviceRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MoneyStepUpServiceTest {

    private static final String DEVICE = "11111111-1111-1111-1111-111111111111";

    @Mock
    private AdminTrustedDeviceRepository trustedDevices;

    @Mock
    private CredentialRepository credentialRepository;

    @Mock
    private TotpService totpService;

    @InjectMocks
    private MoneyStepUpService service;

    private final UUID userId = UUID.randomUUID();
    private final JwtPrincipal admin = new JwtPrincipal(userId, "admin@azence.test", Role.ADMIN, null);

    @Test
    void blocksAMoneyWriteUntilThisDeviceConfirmsTheCode() {
        when(credentialRepository.findById(userId)).thenReturn(Optional.of(enrolled()));
        when(trustedDevices.findById(any())).thenReturn(Optional.empty());

        ForbiddenException error = assertThrows(ForbiddenException.class, () -> service.require(admin, DEVICE));

        assertEquals(MoneyStepUpService.REQUIRED, error.getMessage());
        assertFalse(service.status(admin, DEVICE).confirmed());
    }

    @Test
    void keepsTheConfirmationUntilTheNextLoginClearsIt() {
        when(credentialRepository.findById(userId)).thenReturn(Optional.of(enrolled()));
        when(totpService.verify("secret", "123456")).thenReturn(true);
        AdminTrustedDevice device = new AdminTrustedDevice(userId, DEVICE);
        when(trustedDevices.findById(any())).thenReturn(Optional.of(device));

        service.confirm(admin, "123456", DEVICE);

        assertTrue(service.status(admin, DEVICE).confirmed());
        device.clearMoneyConfirmation();
        assertFalse(service.status(admin, DEVICE).confirmed());
    }

    @Test
    void refusesMoneyWritesWhenAuthenticatorIsOff() {
        when(credentialRepository.findById(userId)).thenReturn(Optional.of(new Credential(userId, "hash")));

        ForbiddenException error = assertThrows(ForbiddenException.class, () -> service.require(admin, DEVICE));

        assertEquals(MoneyStepUpService.TOTP_DISABLED, error.getMessage());
    }

    @Test
    void deviceRowRecordsAndDropsTheConfirmation() {
        AdminTrustedDevice device = new AdminTrustedDevice(userId, DEVICE);
        Instant at = Instant.parse("2026-12-13T18:00:00Z");
        device.confirmMoney(at);
        assertEquals(at, device.getMoneyConfirmedAt());
        device.clearMoneyConfirmation();
        assertNull(device.getMoneyConfirmedAt());
    }

    private Credential enrolled() {
        return new Credential(userId, "hash", "secret", true);
    }
}
