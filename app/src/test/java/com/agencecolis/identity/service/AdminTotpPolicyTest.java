package com.agencecolis.identity.service;

import com.agencecolis.platform.identity.Role;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminTotpPolicyTest {

    private final Instant now = Instant.parse("2026-06-15T12:00:00Z");

    @Test
    void asksForACodeOnANewDeviceOrTheFirstLogin() {
        assertTrue(AdminTotpPolicy.codeRequired(Role.ADMIN, true, null, now));
    }

    @Test
    void skipsTheCodeWithinThirtyMinutesOfLogout() {
        assertFalse(AdminTotpPolicy.codeRequired(Role.ADMIN, true, now.minusSeconds(29 * 60), now));
    }

    @Test
    void asksAgainOnceTheLogoutIsThirtyMinutesOld() {
        assertTrue(AdminTotpPolicy.codeRequired(Role.ADMIN, true, now.minus(AdminTotpPolicy.GRACE), now));
    }

    @Test
    void ignoresAccountsThatAreNotAdminOrNotEnrolled() {
        assertFalse(AdminTotpPolicy.codeRequired(Role.SHIPPER, true, null, now));
        assertFalse(AdminTotpPolicy.codeRequired(Role.ADMIN, false, null, now));
    }
}
