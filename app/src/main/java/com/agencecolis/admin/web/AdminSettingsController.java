package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminPlatformSettingsService;
import com.agencecolis.admin.web.dto.AdminPlatformSettingsResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AdminPlatformSettingsService adminPlatformSettingsService;

    @GetMapping("/api/admin/settings")
    AdminPlatformSettingsResponse settings() {
        return adminPlatformSettingsService.get(SecuritySupport.requireUser());
    }

    @PutMapping("/api/admin/settings")
    AdminPlatformSettingsResponse update(@Valid @RequestBody UpdateSettingsRequest request) {
        return adminPlatformSettingsService.update(
                SecuritySupport.requireUser(),
                request.agenciesOpen(),
                request.tripsOpen(),
                request.promosEnabled(),
                request.disputesEnabled(),
                request.paymentsEnabled(),
                request.payoutsEnabled()
        );
    }

    public record UpdateSettingsRequest(
            boolean agenciesOpen,
            boolean tripsOpen,
            boolean promosEnabled,
            boolean disputesEnabled,
            boolean paymentsEnabled,
            boolean payoutsEnabled
    ) {
    }
}