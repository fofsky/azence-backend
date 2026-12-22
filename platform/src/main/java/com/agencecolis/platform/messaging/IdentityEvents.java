package com.agencecolis.platform.messaging;

import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;

import java.util.UUID;

public final class IdentityEvents {

    public static final String EXCHANGE = "agence.events";
    public static final String USER_REGISTERED = "user.registered";
    public static final String PASSWORD_RESET_REQUESTED = "password.reset.requested";
    public static final String ADMIN_INVITE_REQUESTED = "admin.invite.requested";

    private IdentityEvents() {
    }

    public record UserRegistered(
            UUID userId,
            String email,
            Role role,
            ProviderKind kind,
            String firstName,
            String lastName,
            String commercialName,
            String phone,
            String login,
            String temporaryPassword,
            UUID credentialEventId,
            UUID agencyOwnerId
    ) {
    }

    public record PasswordResetRequested(
            UUID userId,
            String email,
            String code,
            UUID otpChallengeId,
            String purpose,
            String firstName
    ) {
    }

    public record AdminInviteRequested(
            UUID userId,
            String email,
            String link,
            UUID inviteId,
            String firstName
    ) {
    }
}
