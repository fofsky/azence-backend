package com.agencecolis.notification.config;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class EnvoyTemplateApplicationYamlTest {

    private static final Pattern ENVOY_TEMPLATE_LINE = Pattern.compile(
            "\\$\\{ENVOY_TEMPLATE_[A-Z0-9_]+:([^}]*)}"
    );

    @Test
    void versionedYamlHasNoHardcodedSlugDefaults() throws Exception {
        String yaml = Files.readString(Path.of("src/main/resources/application.yml"));
        Matcher matcher = ENVOY_TEMPLATE_LINE.matcher(yaml);
        while (matcher.find()) {
            assertThat(matcher.group(1)).as("ENVOY template default in application.yml").isBlank();
        }
        assertThat(yaml).doesNotContain("azence-otp-fr");
    }

    @Test
    void emptyRecordHasNoActiveSlug() {
        EnvoyTemplateSlugs slugs = new EnvoyTemplateSlugs(
                "", "", "", "", "", "", "", "", "", "",
                "", "", "", "", "", "", "", "", "", "",
                "", "", "", "", "", "", "", "", "", "",
                "", "", "", "", "", ""
        );
        assertThat(slugs.otp()).isBlank();
        assertThat(slugs.paymentReceipt()).isBlank();
    }
}