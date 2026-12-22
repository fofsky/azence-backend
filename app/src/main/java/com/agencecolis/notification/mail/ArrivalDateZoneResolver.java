package com.agencecolis.notification.mail;

import java.time.ZoneId;
import java.util.Locale;
import java.util.Set;

/**
 * Fuseau pour la date d'arrivée colis : destination, puis départ, puis UTC (date seule documentée).
 */
public final class ArrivalDateZoneResolver {

    private static final ZoneId FALLBACK = ZoneId.of("UTC");

    private static final Set<String> US_EAST_HINTS = Set.of(
            "new york", "nyc", "brooklyn", "queens", "bronx", "manhattan",
            "new jersey", "nj", "newark", "jersey city"
    );

    private ArrivalDateZoneResolver() {
    }

    public static ZoneId resolve(String destinationCity, String departureCity, String agencyPhoneCountryIso) {
        ZoneId fromDestination = fromCity(destinationCity);
        if (fromDestination != null) {
            return fromDestination;
        }
        ZoneId fromDeparture = fromCity(departureCity);
        if (fromDeparture != null) {
            return fromDeparture;
        }
        if (agencyPhoneCountryIso != null) {
            String iso = agencyPhoneCountryIso.trim().toUpperCase(Locale.ROOT);
            if ("US".equals(iso)) {
                return ZoneId.of("America/New_York");
            }
            if ("FR".equals(iso)) {
                return ZoneId.of("Europe/Paris");
            }
        }
        return FALLBACK;
    }

    private static ZoneId fromCity(String city) {
        if (city == null || city.isBlank()) {
            return null;
        }
        String normalized = city.toLowerCase(Locale.ROOT);
        for (String hint : US_EAST_HINTS) {
            if (normalized.contains(hint)) {
                return ZoneId.of("America/New_York");
            }
        }
        if (normalized.contains("paris") || normalized.contains("france")) {
            return ZoneId.of("Europe/Paris");
        }
        if (normalized.contains("abidjan") || normalized.contains("côte") || normalized.contains("cote d")) {
            return ZoneId.of("Africa/Abidjan");
        }
        return null;
    }
}