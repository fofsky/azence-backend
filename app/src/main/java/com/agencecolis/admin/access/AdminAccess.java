package com.agencecolis.admin.access;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminAccess {

    public static final String DENIED = "Permission denied.";
    public static final String SUPER_ADMIN_LOCKED = "The super admin cannot be changed.";

    private final UserRepository userRepository;
    private final AdminPermissionRepository permissions;

    @Transactional(readOnly = true)
    public void require(JwtPrincipal principal, AdminPermission permission) {
        if (!allows(principal, permission)) {
            throw new ForbiddenException(DENIED);
        }
    }

    @Transactional(readOnly = true)
    public void requireAny(JwtPrincipal principal, AdminPermission first, AdminPermission second) {
        if (!allows(principal, first) && !allows(principal, second)) {
            throw new ForbiddenException(DENIED);
        }
    }

    @Transactional(readOnly = true)
    public void requireSuperAdmin(JwtPrincipal principal) {
        requireAdmin(principal);
        if (!superAdmin(principal)) {
            throw new ForbiddenException(DENIED);
        }
    }

    @Transactional(readOnly = true)
    public boolean superAdmin(JwtPrincipal principal) {
        return load(principal.id()).isSuperAdmin();
    }

    @Transactional(readOnly = true)
    public List<String> grantedKeys(JwtPrincipal principal) {
        requireAdmin(principal);
        return keysOf(load(principal.id()));
    }

    @Transactional(readOnly = true)
    public List<String> keysOf(User user) {
        if (user.isSuperAdmin()) {
            return AdminPermission.keys();
        }
        return permissions.findByKey_UserId(user.getId()).stream()
                .map(grant -> grant.getKey().getPermission())
                .filter(key -> AdminPermission.parse(key).isPresent())
                .distinct()
                .toList();
    }

    @Transactional
    public void replace(User user, List<String> requested) {
        if (user.getRole() != Role.ADMIN) {
            throw new BadRequestException("Permissions apply to admin accounts.");
        }
        if (user.isSuperAdmin()) {
            throw new ForbiddenException(SUPER_ADMIN_LOCKED);
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : requested) {
            AdminPermission permission = AdminPermission.parse(raw)
                    .orElseThrow(() -> new BadRequestException("Unknown permission."));
            unique.add(permission.key());
        }
        permissions.deleteByKey_UserId(user.getId());
        permissions.flush();
        unique.forEach(key -> permissions.save(new AdminPermissionGrant(user.getId(), key)));
    }

    private boolean allows(JwtPrincipal principal, AdminPermission permission) {
        requireAdmin(principal);
        if (superAdmin(principal)) {
            return true;
        }
        return permissions.findByKey_UserId(principal.id()).stream()
                .anyMatch(grant -> permission.key().equals(grant.getKey().getPermission()));
    }

    private User load(java.util.UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("Account not found."));
    }

    private static void requireAdmin(JwtPrincipal principal) {
        if (principal.role() != Role.ADMIN) {
            throw new ForbiddenException("Admin role required.");
        }
    }
}
