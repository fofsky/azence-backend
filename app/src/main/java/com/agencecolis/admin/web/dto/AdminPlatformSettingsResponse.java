package com.agencecolis.admin.web.dto;

public record AdminPlatformSettingsResponse(
        boolean agenciesOpen,
        boolean tripsOpen,
        boolean promosEnabled,
        boolean disputesEnabled,
        boolean paymentsEnabled,
        boolean payoutsEnabled,
        String paymentsEnvironment
) {
}