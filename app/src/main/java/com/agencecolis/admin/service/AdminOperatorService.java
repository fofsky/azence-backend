package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.service.AdminInviteService;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminOperatorService {

    private final AdminAccess adminAccess;
    private final UserRepository userRepository;
    private final AdminInviteService adminInviteService;

    @Transactional(readOnly = true)
    public OperatorList list(JwtPrincipal principal) {
        adminAccess.requireSuperAdmin(principal);
        List<OperatorAccount> accounts = userRepository.findByRole(Role.ADMIN).stream()
                .map(this::toAccount)
                .sorted(Comparator.comparing(OperatorAccount::superAdmin).reversed()
                        .thenComparing(OperatorAccount::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new OperatorList(accounts, AdminPermission.keys());
    }

    @Transactional
    public OperatorAccount create(JwtPrincipal principal, String displayName, String email) {
        adminAccess.requireSuperAdmin(principal);
        String name = displayName == null ? "" : displayName.trim();
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        if (name.length() < 2) {
            throw new BadRequestException("Display name is too short.");
        }
        if (!normalizedEmail.contains("@")) {
            throw new BadRequestException("Email is invalid.");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email already registered.");
        }
        UUID id = UUID.randomUUID();
        User user = new User(id, normalizedEmail, Role.ADMIN, null, null, null, Instant.now());
        user.setDisplayName(name);
        user.setSuperAdmin(false);
        userRepository.save(user);
        adminInviteService.issue(user);
        return toAccount(user);
    }

    @Transactional
    public OperatorAccount replacePermissions(JwtPrincipal principal, UUID id, List<String> requested) {
        adminAccess.requireSuperAdmin(principal);
        User user = userRepository.findById(id).orElseThrow(() -> new NotFoundException("Account not found."));
        if (user.getRole() != Role.ADMIN) {
            throw new BadRequestException("Permissions apply to admin accounts.");
        }
        if (user.isSuperAdmin()) {
            throw new ForbiddenException(AdminAccess.SUPER_ADMIN_LOCKED);
        }
        adminAccess.replace(user, requested == null ? List.of() : requested);
        return toAccount(user);
    }

    private OperatorAccount toAccount(User user) {
        String name = user.getDisplayName();
        if (name == null || name.isBlank()) {
            String email = user.getEmail();
            int at = email.indexOf('@');
            name = at > 0 ? email.substring(0, at) : email;
        }
        return new OperatorAccount(
                user.getId(),
                user.getEmail(),
                name,
                user.isSuperAdmin(),
                adminAccess.keysOf(user)
        );
    }

    public record OperatorList(List<OperatorAccount> operators, List<String> catalog) {
    }

    public record OperatorAccount(
            UUID id,
            String email,
            String displayName,
            boolean superAdmin,
            List<String> permissions
    ) {
    }
}
