package com.agencecolis.identity;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.service.RefreshTokenService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AccountAccess {

    private static final Set<String> ALLOWED = Set.of("active", "locked", "suspended");

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public void apply(UUID userId, String status) {
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED.contains(normalized)) {
            throw new BadRequestException("Status must be active, locked, or suspended.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        user.setAuthStatus(normalized);
        if (!"active".equals(normalized)) {
            refreshTokenService.revokeAllForUser(userId);
        }
    }
}
