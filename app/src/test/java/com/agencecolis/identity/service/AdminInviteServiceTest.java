package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.AdminInvite;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.messaging.IdentityEventPublisher;
import com.agencecolis.identity.repo.AdminInviteRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.security.TokenHasher;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.identity.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminInviteServiceTest {

    @Mock
    private AdminInviteRepository invites;

    @Mock
    private CredentialRepository credentials;

    @Mock
    private UserRepository users;

    @Mock
    private TokenHasher tokenHasher;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private IdentityEventPublisher events;

    @InjectMocks
    private AdminInviteService service;

    @Test
    void storesTheChosenPasswordOnce() {
        UUID userId = UUID.randomUUID();
        AdminInvite invite = new AdminInvite(UUID.randomUUID(), userId, "hashed", Instant.now().plusSeconds(3600));
        User user = new User(userId, "admin@azence.test", Role.ADMIN, null, null, null, Instant.now());
        when(tokenHasher.hash("raw-token")).thenReturn("hashed");
        when(invites.findByTokenHashAndConsumedAtIsNull("hashed")).thenReturn(Optional.of(invite));
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(credentials.findById(userId)).thenReturn(Optional.empty());
        when(passwordEncoder.encode("password1")).thenReturn("encoded");

        service.accept("raw-token", "password1");

        verify(credentials).save(any());
        assertNotNull(invite.getConsumedAt());
        assertThrows(BadRequestException.class, () -> service.accept("raw-token", "password1"));
        verify(credentials).save(any());
    }

    @Test
    void rejectsAnUnknownToken() {
        when(tokenHasher.hash("missing")).thenReturn("hashed");
        when(invites.findByTokenHashAndConsumedAtIsNull("hashed")).thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.accept("missing", "password1"));
        verify(credentials, never()).save(any());
    }

    @Test
    void secondUseIsRefusedEvenWhenTheRowIsReturned() {
        UUID userId = UUID.randomUUID();
        AdminInvite invite = new AdminInvite(UUID.randomUUID(), userId, "hashed", Instant.now().plusSeconds(3600));
        invite.consume(Instant.now());
        when(tokenHasher.hash("raw-token")).thenReturn("hashed");
        when(invites.findByTokenHashAndConsumedAtIsNull("hashed")).thenReturn(Optional.of(invite));
        assertThrows(BadRequestException.class, () -> service.accept("raw-token", "password1"));
        verify(users, never()).findById(any());
    }
}
