package com.agencecolis.admin.access;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum AdminPermission {
    DASHBOARD_READ("dashboard.read"),
    AGENCIES_READ("agencies.read"),
    AGENCIES_UPDATE("agencies.update"),
    SHIPPERS_READ("shippers.read"),
    SHIPPERS_UPDATE("shippers.update"),
    TRIPS_READ("trips.read"),
    REQUESTS_READ("requests.read"),
    SHIPMENTS_READ("shipments.read"),
    AUDIT_READ("audit.read"),
    REVENUES_SUBSCRIPTIONS_READ("revenues.subscriptions.read"),
    REVENUES_SUBSCRIPTIONS_UPDATE("revenues.subscriptions.update"),
    REVENUES_PARCELS_READ("revenues.parcels.read"),
    DISPUTES_READ("disputes.read"),
    DISPUTES_UPDATE("disputes.update"),
    CITIES_READ("cities.read"),
    CITIES_CREATE("cities.create"),
    CITIES_UPDATE("cities.update"),
    PROMOS_READ("promos.read"),
    PROMOS_CREATE("promos.create"),
    PROMOS_UPDATE("promos.update"),
    PROMOS_DELETE("promos.delete"),
    USERS_READ("users.read"),
    USERS_CREATE("users.create"),
    USERS_UPDATE("users.update"),
    SETTINGS_READ("settings.read"),
    SETTINGS_UPDATE("settings.update");

    private final String key;

    AdminPermission(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static List<String> keys() {
        return Arrays.stream(values()).map(AdminPermission::key).toList();
    }

    public static Optional<AdminPermission> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String value = raw.trim();
        return Arrays.stream(values()).filter(item -> item.key.equals(value)).findFirst();
    }
}
