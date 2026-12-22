package com.agencecolis.notification.mail;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class ArrivalDateZoneResolverTest {

    @Test
    void newYorkDestinationUsesUsEasternNearUtcMidnight() {
        ZoneId zone = ArrivalDateZoneResolver.resolve("New York, NY", "Paris", "FR");
        assertThat(zone).isEqualTo(ZoneId.of("America/New_York"));
        Instant utcLate = Instant.parse("2026-01-15T04:30:00Z");
        String nyDate = EmailVariableFormatter.formatDateOnly(utcLate, zone, AzenceEmailLocale.EN);
        String utcDate = EmailVariableFormatter.formatDateOnly(utcLate, ZoneId.of("UTC"), AzenceEmailLocale.EN);
        assertThat(nyDate).isNotEqualTo(utcDate);
    }

    @Test
    void unknownCitiesFallBackToUtc() {
        assertThat(ArrivalDateZoneResolver.resolve("Lomé", "", null)).isEqualTo(ZoneId.of("UTC"));
    }
}