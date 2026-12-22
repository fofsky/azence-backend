package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.repo.DeliveryRepository;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.MailLocaleResolver;
import com.agencecolis.platform.mail.MailVariableFormatter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailLanguageTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private EmailSender emailSender;
    @Mock
    private EnvoyMailClient envoyMailClient;

    @Test
    void frenchLocaleSelectsFrenchSlug() {
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFrAndEn());
        assertThat(registry.slug(AzenceEmailEvent.OTP, AzenceEmailLocale.FR)).isEqualTo("azence-otp-fr");
        assertThat(registry.resolveSendLocale(AzenceEmailEvent.OTP, MailLocale.FR)).isEqualTo(MailLocale.FR);
    }

    @Test
    void englishLocaleSelectsEnglishSlugWhenConfigured() {
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFrAndEn());
        assertThat(registry.slug(AzenceEmailEvent.OTP, AzenceEmailLocale.EN)).isEqualTo("azence-otp-en");
        assertThat(registry.resolveSendLocale(AzenceEmailEvent.OTP, MailLocale.EN)).isEqualTo(MailLocale.EN);
    }

    @Test
    void englishWithoutEnglishSlugFallsBackToFrenchSlug() {
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFr());
        assertThat(registry.slug(AzenceEmailEvent.OTP, AzenceEmailLocale.EN)).isEqualTo("azence-otp-fr");
        assertThat(registry.resolveSendLocale(AzenceEmailEvent.OTP, MailLocale.EN)).isEqualTo(MailLocale.FR);
    }

    @Test
    void unknownLanguageDefaultsToFrench() {
        assertThat(MailLocaleResolver.resolvePreferredLanguage(null)).isEqualTo(MailLocale.FR);
        assertThat(MailLocaleResolver.resolvePreferredLanguage("")).isEqualTo(MailLocale.FR);
        assertThat(MailLocaleResolver.resolvePreferredLanguage("de")).isEqualTo(MailLocale.FR);
        assertThat(MailLocaleResolver.resolvePreferredLanguage("pt-BR")).isEqualTo(MailLocale.FR);
        assertThat(AzenceEmailLocaleResolver.resolvePreferredLanguage("klingon")).isEqualTo(AzenceEmailLocale.FR);
        assertThat(MailLocaleResolver.recipientDefault()).isEqualTo(MailLocale.FR);
    }

    @Test
    void bothSlugsEmptyUsesLegacyMatrix() {
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(envoyMailClient.configured()).thenReturn(true);
        when(envoyMailClient.sendLegacyHtml(any())).thenReturn(
                new EnvoySendResult("msg_legacy", "queued", "legacy-html", "1", false));
        NotifyProperties properties = new NotifyProperties(
                "from", "inbox", true, false, false,
                "https://azence.io", "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        TemplateEmailDispatcher dispatcher = new TemplateEmailDispatcher(
                deliveryRepository,
                emailSender,
                Optional.of(envoyMailClient),
                new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.empty()),
                properties
        );
        dispatcher.dispatch(TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .locale(AzenceEmailLocale.EN)
                .idempotencyKey("otp:uid:challenge")
                .legacy("Code", "Corps")
                .build());
        verify(envoyMailClient).sendLegacyHtml(any());
    }

    @Test
    void englishFallbackToFrenchSlugSendsFrenchTemplateAndFrenchVariables() {
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(envoyMailClient.configured()).thenReturn(true);
        when(envoyMailClient.sendTemplate(any(), any())).thenReturn(
                new EnvoySendResult("msg_1", "queued", "azence-otp-fr", "1", false));
        NotifyProperties properties = new NotifyProperties(
                "from", "inbox", true, false, false,
                "https://azence.io", "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFr());
        TemplateEmailDispatcher dispatcher = new TemplateEmailDispatcher(
                deliveryRepository, emailSender, Optional.of(envoyMailClient), registry, properties
        );
        MailLocale sendLocale = registry.resolveSendLocale(AzenceEmailEvent.OTP, MailLocale.EN);
        dispatcher.dispatch(TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .locale(sendLocale == MailLocale.EN ? AzenceEmailLocale.EN : AzenceEmailLocale.FR)
                .variable("prenom", MailVariableFormatter.greetingName(null, sendLocale))
                .variable("montant", MailVariableFormatter.formatAmount(1234, "EUR", sendLocale))
                .variable("date", MailVariableFormatter.formatDateOnly(
                        Instant.parse("2026-01-15T12:00:00Z"), ZoneId.of("UTC"), sendLocale))
                .idempotencyKey("otp:uid:challenge-en-fallback")
                .legacy("Code", "Corps")
                .build());
        verify(envoyMailClient).sendTemplate(eq("azence-otp-fr"), any());
        assertThat(sendLocale).isEqualTo(MailLocale.FR);
        assertThat(MailVariableFormatter.greetingName(null, sendLocale)).isEqualTo("à vous");
        assertThat(MailVariableFormatter.formatAmount(1234, "EUR", sendLocale)).isEqualTo("12,34");
        assertThat(MailVariableFormatter.formatDateOnly(
                Instant.parse("2026-01-15T12:00:00Z"), ZoneId.of("UTC"), sendLocale)).contains("janvier");
    }

    @Test
    void englishVariablesUseEnglishFormatting() {
        assertThat(MailVariableFormatter.greetingName(null, MailLocale.EN)).isEqualTo("there");
        assertThat(MailVariableFormatter.formatAmount(1234, "EUR", MailLocale.EN)).isEqualTo("12.34");
        assertThat(MailVariableFormatter.formatDateOnly(
                Instant.parse("2026-01-15T12:00:00Z"), ZoneId.of("UTC"), MailLocale.EN)).contains("January");
        assertThat(MailVariableFormatter.formatInstant(
                Instant.parse("2026-01-15T12:00:00Z"), ZoneId.of("UTC"), MailLocale.EN)).contains("at");
    }
}
