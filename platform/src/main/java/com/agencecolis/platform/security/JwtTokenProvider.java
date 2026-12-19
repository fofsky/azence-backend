package com.agencecolis.platform.security;

import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

public class JwtTokenProvider {

    public static final String CLAIM_TYP = "typ";
    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_KIND = "kind";
    public static final String TYP_ACCESS = "access";
    public static final String TYP_REFRESH = "refresh";
    public static final String TYP_MFA = "mfa";
    private static final Duration MFA_TTL = Duration.ofMinutes(5);

    private final SecretKey signingKey;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public JwtTokenProvider(String secret, Duration accessTtl, Duration refreshTtl) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT secret must contain at least 32 bytes");
        }
        if (accessTtl == null || accessTtl.isNegative() || accessTtl.isZero()) {
            throw new IllegalArgumentException("JWT access TTL must be positive");
        }
        if (refreshTtl == null || refreshTtl.isNegative() || refreshTtl.isZero()) {
            throw new IllegalArgumentException("JWT refresh TTL must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    public Duration getAccessTtl() {
        return accessTtl;
    }

    public Duration getRefreshTtl() {
        return refreshTtl;
    }

    public String generateAccessToken(JwtPrincipal principal) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTtl);
        var builder = Jwts.builder()
                .subject(principal.id().toString())
                .claim(CLAIM_TYP, TYP_ACCESS)
                .claim(CLAIM_EMAIL, principal.email())
                .claim(CLAIM_ROLE, principal.role().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt));
        if (principal.kind() != null) {
            builder.claim(CLAIM_KIND, principal.kind().name());
        }
        return builder.signWith(signingKey).compact();
    }

    public String generateMfaToken(JwtPrincipal principal) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(principal.id().toString())
                .claim(CLAIM_TYP, TYP_MFA)
                .claim(CLAIM_EMAIL, principal.email())
                .claim(CLAIM_ROLE, principal.role().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(MFA_TTL)));
        if (principal.kind() != null) {
            builder.claim(CLAIM_KIND, principal.kind().name());
        }
        return builder.signWith(signingKey).compact();
    }

    public JwtPrincipal parseMfaToken(String token) {
        try {
            Claims claims = parseClaims(token);
            if (!TYP_MFA.equals(claims.get(CLAIM_TYP, String.class))) {
                throw new IllegalArgumentException("Not an MFA token");
            }
            return toPrincipal(claims);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid MFA token");
        }
    }

    public String generateRefreshToken(UUID userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .claim(CLAIM_TYP, TYP_REFRESH)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(refreshTtl)))
                .signWith(signingKey)
                .compact();
    }

    public JwtPrincipal parseAccessToken(String token) {
        Claims claims = parseClaims(token);
        String typ = claims.get(CLAIM_TYP, String.class);
        if (typ != null && !TYP_ACCESS.equals(typ)) {
            throw new IllegalArgumentException("Not an access token");
        }
        return toPrincipal(claims);
    }

    public UUID parseRefreshSubject(String token) {
        Claims claims = parseClaims(token);
        if (!TYP_REFRESH.equals(claims.get(CLAIM_TYP, String.class))) {
            throw new IllegalArgumentException("Not a refresh token");
        }
        return UUID.fromString(claims.getSubject());
    }

    public boolean isRefreshToken(String token) {
        try {
            return TYP_REFRESH.equals(parseClaims(token).get(CLAIM_TYP, String.class));
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public boolean isTokenExpired(String token) {
        try {
            return parseClaims(token).getExpiration().before(new Date());
        } catch (ExpiredJwtException ex) {
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return true;
        }
    }

    public static String stripBearer(String header) {
        if (header == null) {
            return null;
        }
        String trimmed = header.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        return trimmed;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private static JwtPrincipal toPrincipal(Claims claims) {
        Role role = Role.valueOf(claims.get(CLAIM_ROLE, String.class));
        String kindValue = claims.get(CLAIM_KIND, String.class);
        ProviderKind kind = kindValue == null || kindValue.isBlank() ? null : ProviderKind.valueOf(kindValue);
        return new JwtPrincipal(
                UUID.fromString(claims.getSubject()),
                claims.get(CLAIM_EMAIL, String.class),
                role,
                kind
        );
    }
}
