package com.agencecolis.notification.config;

import com.agencecolis.notification.mail.EnvoyMailClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class NotifyConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(NotifyConfiguration.class, MailClientTestConfiguration.class)
            .withPropertyValues(
                    "agence.mail.from=AZENCE <no-reply@azence.io>",
                    "agence.mail.contact-inbox=contact@azence.io",
                    "agence.mail.email-enabled=false",
                    "agence.mail.stripe-emails-enabled=false",
                    "agence.mail.legacy-fallback-on-config-error=false",
                    "agence.mail.app-public-url=https://azence.io",
                    "agence.mail.agency-dashboard-url=https://azence.io/dashboard",
                    "agence.mail.envoy.base-url=https://envoy.example.test/api/v1",
                    "agence.mail.envoy.api-key=test-envoy-key",
                    "agence.mail.envoy.webhook-secret=",
                    "agence.mail.envoy-templates.contact-notification=azence-contact-notification-fr"
            );

    @Test
    void registersSingleConfiguredEnvoyClientAndReadsContactSlug() {
        contextRunner.run(context -> {
            assertThat(context.getBeansOfType(EnvoyMailClient.class)).hasSize(1);
            EnvoyMailClient client = context.getBean(EnvoyMailClient.class);
            assertThat(client.configured()).isTrue();
            assertThat(context.getBean(EnvoyTemplateSlugs.class).contactNotification())
                    .isEqualTo("azence-contact-notification-fr");
        });
    }

    @Configuration
    static class MailClientTestConfiguration {

        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }

        @Bean
        JavaMailSender javaMailSender() {
            return mock(JavaMailSender.class);
        }
    }
}
