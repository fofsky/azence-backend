package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.AdminInvite;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.messaging.IdentityEventPublisher;
import com.agencecolis.identity.repo.AdminInviteRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.security.TokenHasher;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminInviteService {

    public static final Duration TTL = Duration.ofHours(8);
    static final String INVALID = "Invalid or expired invite.";

    private final AdminInviteRepository invites;
    private final CredentialRepository credentials;
    private final UserRepository users;
    private final TokenHasher tokenHasher;
    private final PasswordEncoder passwordEncoder;
    private final IdentityEventPublisher events;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${agence.admin.public-url:http://localhost:5173}")
    private String publicUrl;

    @Transactional
    public void issue(User user) {
        Instant now = Instant.now();
        invites.findByUserIdAndConsumedAtIsNull(user.getId()).forEach(invite -> invite.consume(now));
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID inviteId = UUID.randomUUID();
        invites.save(new AdminInvite(
                inviteId,
                user.getId(),
                tokenHasher.hash(token),
                now.plus(TTL)
        ));
        events.adminInviteRequested(new IdentityEvents.AdminInviteRequested(
                user.getId(),
                user.getEmail(),
                link(token),
                inviteId,
                user.getDisplayName()
        ));
    }

    @Transactional
    public void accept(String token, String password) {
        if (token == null || token.isBlank() || password == null || password.length() < 8 || password.length() > 72) {
            throw new BadRequestException(INVALID);
        }
        Instant now = Instant.now();
        AdminInvite invite = invites.findByTokenHashAndConsumedAtIsNull(tokenHasher.hash(token.trim()))
                .filter(row -> row.isActive(now))
                .orElseThrow(() -> new BadRequestException(INVALID));
        User user = users.findById(invite.getUserId()).orElseThrow(() -> new NotFoundException("Account not found."));
        Credential credential = credentials.findById(user.getId()).orElse(null);
        if (credential == null) {
            credentials.save(new Credential(user.getId(), passwordEncoder.encode(password)));
        } else {
            credential.setPasswordHash(passwordEncoder.encode(password));
        }
        invite.consume(now);
    }

    private String link(String token) {
        String origin = publicUrl == null ? "http://localhost:5173" : publicUrl.trim();
        while (origin.endsWith("/")) {
            origin = origin.substring(0, origin.length() - 1);
        }
        return origin + "/activer-compte?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }
}
