package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.domain.PlatformSettings;
import com.agencecolis.admin.repo.PlatformSettingsRepository;
import com.agencecolis.admin.web.dto.AdminPlatformSettingsResponse;
import com.agencecolis.payments.config.StripeModeProperties;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminPlatformSettingsService {

    private final PlatformSettingsRepository platformSettingsRepository;
    private final StripeModeProperties stripeModeProperties;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public AdminPlatformSettingsResponse get(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.SETTINGS_READ);
        return toResponse(requireSettings());
    }

    @Transactional
    public AdminPlatformSettingsResponse update(
            JwtPrincipal principal,
            boolean agenciesOpen,
            boolean tripsOpen,
            boolean promosEnabled,
            boolean disputesEnabled,
            boolean paymentsEnabled,
            boolean payoutsEnabled
    ) {
        adminAccess.require(principal, AdminPermission.SETTINGS_UPDATE);
        PlatformSettings settings = requireSettings();
        settings.update(
                agenciesOpen,
                tripsOpen,
                promosEnabled,
                disputesEnabled,
                paymentsEnabled,
                payoutsEnabled
        );
        return toResponse(settings);
    }

    private PlatformSettings requireSettings() {
        return platformSettingsRepository.findById(PlatformSettings.SINGLETON_ID)
                .orElseThrow(() -> new NotFoundException("Platform settings not found."));
    }

    private AdminPlatformSettingsResponse toResponse(PlatformSettings settings) {
        return new AdminPlatformSettingsResponse(
                settings.isAgenciesOpen(),
                settings.isTripsOpen(),
                settings.isPromosEnabled(),
                settings.isDisputesEnabled(),
                settings.isPaymentsEnabled(),
                settings.isPayoutsEnabled(),
                paymentsEnvironment()
        );
    }

    private String paymentsEnvironment() {
        return stripeModeProperties.resolvedEnvironment();
    }

}