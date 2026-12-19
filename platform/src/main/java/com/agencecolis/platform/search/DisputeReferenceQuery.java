package com.agencecolis.platform.search;

import com.agencecolis.platform.ids.PublicIdFormat;
import com.agencecolis.platform.ids.ShipmentTrackingCodes;

import java.util.Locale;
import java.util.UUID;

/**
 * Recherche par fragment : UUID litige / trajet (≥6 hex) ou colis {@code PKG_} + hex (≥6).
 */
public final class DisputeReferenceQuery {

    private static final int MIN_HEX_FRAGMENT = PublicIdFormat.SHORT_HEX_LENGTH;
    private static final int MIN_TRACKING_FRAGMENT = PublicIdFormat.minParcelSearchLength();
    private static final int MIN_UUID_FRAGMENT = PublicIdFormat.SHORT_HEX_LENGTH;

    private final String raw;
    private final String trackingNeedle;
    private final String hexNeedle;
    private final UUID exactUuid;

    private DisputeReferenceQuery(String raw, String trackingNeedle, String hexNeedle, UUID exactUuid) {
        this.raw = raw;
        this.trackingNeedle = trackingNeedle;
        this.hexNeedle = hexNeedle;
        this.exactUuid = exactUuid;
    }

    public static DisputeReferenceQuery parse(String input) {
        String raw = input == null ? "" : input.trim();
        if (raw.isEmpty()) {
            return new DisputeReferenceQuery("", "", "", null);
        }
        UUID exactUuid = tryParseUuid(raw);
        String trackingNeedle = ShipmentTrackingCodes.normalizeQuery(raw);
        String hexBody = trackingNeedle;
        if (hexBody.startsWith(ShipmentTrackingCodes.PREFIX.toLowerCase(Locale.ROOT))) {
            hexBody = hexBody.substring(ShipmentTrackingCodes.PREFIX.length());
        }
        String hexNeedle = hexBody.matches("[0-9a-f]+") ? hexBody : "";
        return new DisputeReferenceQuery(raw, trackingNeedle, hexNeedle, exactUuid);
    }

    public String raw() {
        return raw;
    }

    public boolean isEmpty() {
        return raw.isEmpty();
    }

    public boolean tooShortToSearch() {
        if (isEmpty() || exactUuid != null) {
            return false;
        }
        boolean trackingOk = trackingNeedle.length() >= MIN_TRACKING_FRAGMENT;
        boolean hexOk = hexNeedle.length() >= MIN_HEX_FRAGMENT;
        return !trackingOk && !hexOk;
    }

    public String trackingNeedle() {
        return trackingNeedle;
    }

    public String hexNeedle() {
        return hexNeedle;
    }

    public UUID exactUuid() {
        return exactUuid;
    }

    public boolean matchesTrackingCode(String trackingCode) {
        if (isEmpty()) {
            return true;
        }
        if (trackingCode == null) {
            return false;
        }
        if (hexNeedle.length() >= MIN_HEX_FRAGMENT) {
            String normalizedCode = ShipmentTrackingCodes.normalizeQuery(trackingCode);
            return normalizedCode.contains(hexNeedle);
        }
        if (trackingNeedle.length() >= MIN_TRACKING_FRAGMENT) {
            String normalizedCode = ShipmentTrackingCodes.normalizeQuery(trackingCode);
            return normalizedCode.contains(trackingNeedle);
        }
        return false;
    }

    public int minTrackingFragment() {
        return MIN_TRACKING_FRAGMENT;
    }

    public int minHexFragment() {
        return MIN_HEX_FRAGMENT;
    }

    public int minUuidFragment() {
        return MIN_UUID_FRAGMENT;
    }

    private static UUID tryParseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            String compact = value.replace("-", "");
            if (compact.length() != 32 || !compact.matches("(?i)[0-9a-f]{32}")) {
                return null;
            }
            String dashed = compact.replaceFirst(
                    "(?i)([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})",
                    "$1-$2-$3-$4-$5"
            );
            try {
                return UUID.fromString(dashed);
            } catch (IllegalArgumentException ignoredAgain) {
                return null;
            }
        }
    }
}