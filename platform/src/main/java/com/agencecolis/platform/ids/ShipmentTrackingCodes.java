package com.agencecolis.platform.ids;

import java.util.Locale;
import java.util.UUID;

/** N° colis public : {@code PKG_} + UUID sans tirets (hex minuscules). */
public final class ShipmentTrackingCodes {

    public static final String PREFIX = "PKG_";
    public static final int TRACKING_LENGTH = PREFIX.length() + 32;

    private ShipmentTrackingCodes() {
    }

    public static String fromShipmentId(UUID shipmentId) {
        return PREFIX + shipmentId.toString().replace("-", "").toLowerCase(Locale.ROOT);
    }

    /** Normalise une saisie recherche ou scan (minuscules, sans espaces ni tirets dans la partie hex). */
    public static String normalizeQuery(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.startsWith(PREFIX.toLowerCase(Locale.ROOT))) {
            return PREFIX.toLowerCase(Locale.ROOT) + trimmed.substring(PREFIX.length()).replace("-", "");
        }
        if (trimmed.startsWith("pkg")) {
            String rest = trimmed.substring(3).replace("-", "");
            return PREFIX.toLowerCase(Locale.ROOT) + rest;
        }
        return trimmed.replace("-", "").replace(" ", "");
    }
}