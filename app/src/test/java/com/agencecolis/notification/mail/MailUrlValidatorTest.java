package com.agencecolis.notification.mail;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MailUrlValidatorTest {

    @Test
    void productionRejectsLocalhostHttp() {
        var result = MailUrlValidator.validateCustomerFacingUrl(
                "http://localhost:3000/dashboard",
                "APP_PUBLIC_URL",
                new String[]{"prod"}
        );
        assertThat(result.allowed()).isFalse();
    }

    @Test
    void productionAcceptsHttps() {
        var result = MailUrlValidator.validateCustomerFacingUrl(
                "https://azence.io/app",
                "APP_PUBLIC_URL",
                new String[]{"production"}
        );
        assertThat(result.allowed()).isTrue();
    }

    @Test
    void nonProductionAllowsLocalhostForDev() {
        var result = MailUrlValidator.validateCustomerFacingUrl(
                "http://localhost:5173/activer",
                "ADMIN_PUBLIC_URL",
                new String[]{"dev"}
        );
        assertThat(result.allowed()).isTrue();
    }
}