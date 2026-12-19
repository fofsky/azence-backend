package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.PushToken;
import com.agencecolis.identity.repo.PushTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PushTokenService {

    private final PushTokenRepository pushTokenRepository;

    @Transactional
    public void save(UUID userId, String token, String platform) {
        String normalized = token.trim();
        PushToken existing = pushTokenRepository.findByToken(normalized).orElse(null);
        Instant now = Instant.now();
        if (existing == null) {
            pushTokenRepository.save(new PushToken(UUID.randomUUID(), userId, normalized, platform, now));
            return;
        }
        existing.reassign(userId, platform, now);
    }

    @Transactional
    public void delete(UUID userId, String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        pushTokenRepository.findByToken(token.trim())
                .filter(row -> row.getUserId().equals(userId))
                .ifPresent(pushTokenRepository::delete);
    }

    @Transactional(readOnly = true)
    public List<String> tokensOf(UUID userId) {
        return pushTokenRepository.findByUserId(userId).stream()
                .map(PushToken::getToken)
                .toList();
    }

    @Transactional
    public void deleteTokens(Collection<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        pushTokenRepository.deleteByTokenIn(tokens);
    }
}
