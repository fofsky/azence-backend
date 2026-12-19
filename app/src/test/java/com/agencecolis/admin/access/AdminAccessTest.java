package com.agencecolis.admin.access;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAccessTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AdminPermissionRepository permissions;

    @InjectMocks
    private AdminAccess adminAccess;

    private final UUID userId = UUID.randomUUID();
    private final JwtPrincipal principal = new JwtPrincipal(userId, "admin@azence.test", Role.ADMIN, null);

    @Test
    void letsTheSuperAdminThroughEveryPermission() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user(true)));

        assertDoesNotThrow(() -> adminAccess.require(principal, AdminPermission.PROMOS_DELETE));
    }

    @Test
    void deniesAnAdminWhoLacksThePermission() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user(false)));
        when(permissions.findByKey_UserId(userId)).thenReturn(List.of());

        ForbiddenException error = assertThrows(
                ForbiddenException.class,
                () -> adminAccess.require(principal, AdminPermission.PROMOS_DELETE)
        );

        assertEquals(AdminAccess.DENIED, error.getMessage());
    }

    @Test
    void refusesToReplaceTheSuperAdminPermissions() {
        ForbiddenException error = assertThrows(
                ForbiddenException.class,
                () -> adminAccess.replace(user(true), List.of(AdminPermission.PROMOS_DELETE.key()))
        );

        assertEquals(AdminAccess.SUPER_ADMIN_LOCKED, error.getMessage());
    }

    private User user(boolean superAdmin) {
        User user = new User(userId, "admin@azence.test", Role.ADMIN, null, null, null, Instant.now());
        user.setSuperAdmin(superAdmin);
        return user;
    }
}
