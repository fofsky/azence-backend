package com.agencecolis.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    private static final List<String> EXPECTED_ORIGINS = List.of(
            "https://azence.io",
            "https://www.azence.io",
            "https://admin.azence.io",
            "http://localhost:5173",
            "http://localhost:3000",
            "http://localhost:8081"
    );

    private CorsConfiguration cors;

    @BeforeEach
    void loadConfiguration() {
        var source = new CorsConfig(new CorsProperties(EXPECTED_ORIGINS)).corsConfigurationSource();
        cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/billing/stripe-config"));
        assertThat(cors).isNotNull();
    }

    @Test
    void allowsTheSixExactAzenceOrigins() {
        assertThat(cors.getAllowedOriginPatterns()).containsExactlyElementsOf(EXPECTED_ORIGINS);
        for (String origin : EXPECTED_ORIGINS) {
            assertThat(cors.checkOrigin(origin)).isEqualTo(origin);
        }
    }

    @Test
    void configuredOriginsHaveNoLeadingOrTrailingWhitespace() {
        assertThat(cors.getAllowedOriginPatterns())
                .isNotEmpty()
                .allSatisfy(origin -> assertThat(origin).isEqualTo(origin.strip()));
    }

    @Test
    void rejectsUnknownOrigin() {
        assertThat(cors.checkOrigin("https://example.com")).isNull();
    }

    @Test
    void rejectsWildcardsAndUnlistedLocalhostPorts() {
        assertThat(cors.getAllowedOriginPatterns())
                .doesNotContain("*", "http://localhost:*")
                .noneMatch(origin -> origin.contains("*"));
        assertThat(cors.checkOrigin("http://localhost:9999")).isNull();
        assertThat(cors.checkOrigin("http://127.0.0.1:3000")).isNull();
    }
}
