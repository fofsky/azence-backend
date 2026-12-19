package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.RefreshToken;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.RefreshTokenRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.InvalidRefreshTokenException;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.platform.security.JwtTokenProvider;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Transactional
    public String issue(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(jwtTokenProvider.getRefreshTtl());
        String token = jwtTokenProvider.generateRefreshToken(user.getId());
        refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                sha256(token),
                expiresAt,
                now
        ));
        return token;
    }

    @Transactional
    public IssuedTokens refresh(String refreshToken) {
        RefreshToken stored = consumeValid(refreshToken);
        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(InvalidRefreshTokenException::new);
        if ("locked".equalsIgnoreCase(user.getAuthStatus())) {
            throw new ForbiddenException("Account is locked.");
        }
        refreshTokenRepository.delete(stored);
        return issuePair(user);
    }

    @Transactional
    public IssuedTokens issuePair(User user) {
        JwtPrincipal principal = new JwtPrincipal(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getProviderKind()
        );
        String access = jwtTokenProvider.generateAccessToken(principal);
        String refresh = issue(user);
        Instant expiresAt = Instant.now().plus(jwtTokenProvider.getAccessTtl());
        return new IssuedTokens(access, refresh, expiresAt, principal);
    }

    @Transactional
    public void revoke(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(sha256(refreshToken))
                .ifPresent(refreshTokenRepository::delete);
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        refreshTokenRepository.deleteByUserId(userId);
    }

    private RefreshToken consumeValid(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        if (!jwtTokenProvider.isRefreshToken(refreshToken) || jwtTokenProvider.isTokenExpired(refreshToken)) {
            throw new InvalidRefreshTokenException();
        }
        UUID subject;
        try {
            subject = jwtTokenProvider.parseRefreshSubject(refreshToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new InvalidRefreshTokenException();
        }
        RefreshToken stored = refreshTokenRepository.findByTokenHash(sha256(refreshToken))
                .orElseThrow(InvalidRefreshTokenException::new);
        if (!stored.isActive(Instant.now()) || !stored.getUserId().equals(subject)) {
            refreshTokenRepository.delete(stored);
            throw new InvalidRefreshTokenException();
        }
        return stored;
    }

    private static String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash refresh token", ex);
        }
    }

    public record IssuedTokens(String accessToken, String refreshToken, Instant expiresAt, JwtPrincipal user) {
    }
}
