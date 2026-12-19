package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminUserService;
import com.agencecolis.admin.web.dto.AdminUserResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping("/api/admin/users")
    List<AdminUserResponse> list() {
        return adminUserService.list(SecuritySupport.requireUser());
    }

    @PostMapping("/api/admin/users")
    @ResponseStatus(HttpStatus.CREATED)
    AdminUserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return adminUserService.create(
                SecuritySupport.requireUser(),
                request.kind(),
                request.displayName(),
                request.email()
        );
    }

    @PostMapping("/api/admin/users/{id}/status")
    AdminUserResponse status(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
        return adminUserService.setStatus(SecuritySupport.requireUser(), id, request.status());
    }

    @PostMapping("/api/admin/users/{id}/password")
    AdminUserResponse password(@PathVariable UUID id, @Valid @RequestBody PasswordRequest request) {
        return adminUserService.changePassword(
                SecuritySupport.requireUser(),
                id,
                request.currentPassword(),
                request.newPassword()
        );
    }

    @PostMapping("/api/admin/users/{id}/password-reset")
    AdminUserResponse reset(@PathVariable UUID id) {
        return adminUserService.requestReset(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/users/{id}/subscription")
    AdminUserResponse subscription(@PathVariable UUID id, @Valid @RequestBody SubscriptionRequest request) {
        return adminUserService.grantSubscription(
                SecuritySupport.requireUser(),
                id,
                request.plan(),
                request.units()
        );
    }

    public record CreateUserRequest(
            @NotBlank String kind,
            @NotBlank @Size(min = 2, max = 160) String displayName,
            @NotBlank @Email String email
    ) {
        public CreateUserRequest {
            kind = kind == null ? "" : kind.trim();
            displayName = displayName == null ? "" : displayName.trim();
            email = email == null ? "" : email.trim();
        }
    }

    public record StatusRequest(@NotBlank String status) {
    }

    public record PasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {
    }

    public record SubscriptionRequest(
            @NotBlank String plan,
            @Min(1) @Max(12) int units
    ) {
    }
}
