package com.agencecolis.identity.service;

import com.agencecolis.platform.identity.Role;

import java.time.Duration;
import java.time.Instant;

/**
 * Code TOTP exigé à la connexion admin.
 * {@code deviceLastLogoutAt} est celui de cet appareil : absent si l’appareil est nouveau
 * ou s’il ne s’est jamais déconnecté ici. Le retour sans code ne vaut que moins de 30 minutes
 * après la déconnexion du même appareil.
 */
public final class AdminTotpPolicy {

    public static final Duration GRACE = Duration.ofMinutes(30);

    private AdminTotpPolicy() {
    }

    public static boolean codeRequired(Role role, boolean totpEnabled, Instant deviceLastLogoutAt, Instant now) {
        if (role != Role.ADMIN || !totpEnabled) {
            return false;
        }
        if (deviceLastLogoutAt == null) {
            return true;
        }
        return !deviceLastLogoutAt.plus(GRACE).isAfter(now);
    }
}
