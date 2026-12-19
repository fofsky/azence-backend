package com.agencecolis.platform.ids;

import java.util.Locale;
import java.util.UUID;

/** Affichage court et longueur minimale de recherche pour colis, trajets et litiges. */
public final class PublicIdFormat {

    public static final int SHORT_HEX_LENGTH = 6;

    private PublicIdFormat() {
    }

    /** {@code PKG_} + 6 premiers caractères hex du n° colis. */
    public static String displayParcelTracking(String trackingCode) {
        if (trackingCode == null || trackingCode.isBlank()) {
            return "";
        }
        String normalized = ShipmentTrackingCodes.normalizeQuery(trackingCode);
        String prefix = ShipmentTrackingCodes.PREFIX.toLowerCase(Locale.ROOT);
        if (!normalized.startsWith(prefix)) {
            return trackingCode;
        }
        String hex = normalized.substring(prefix.length());
        if (hex.isEmpty()) {
            return prefix;
        }
        int end = Math.min(SHORT_HEX_LENGTH, hex.length());
        return prefix + hex.substring(0, end);
    }

    /** 6 premiers caractères hex d’un UUID (trajet, litige, etc.). */
    public static String displayUuidShort(UUID id) {
        if (id == null) {
            return "";
        }
        return displayUuidShort(id.toString());
    }

    public static String displayUuidShort(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        String hex = id.replace("-", "").toLowerCase(Locale.ROOT);
        if (hex.length() <= SHORT_HEX_LENGTH) {
            return hex;
        }
        return hex.substring(0, SHORT_HEX_LENGTH);
    }

    public static int minSearchHexLength() {
        return SHORT_HEX_LENGTH;
    }

    /** Longueur minimale de saisie pour un n° colis ({@code pkg_} + 6 hex). */
    public static int minParcelSearchLength() {
        return ShipmentTrackingCodes.PREFIX.length() + SHORT_HEX_LENGTH;
    }
}