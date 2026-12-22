package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.EnvoyTemplateSlugs;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.repo.DeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LegacyEmailMatrixTest {

    @Mock
    DeliveryRepository deliveryRepository;
    @Mock
    EmailSender emailSender;
    @Mock
    EnvoyMailClient envoyMailClient;

    private NotifyProperties enabledEnvoy;

    @BeforeEach
    void baseMocks() {
        enabledEnvoy = new NotifyProperties(
                "AZENCE <no-reply@azence.io>", "contact@azence.io",
                true, false, false,
                "https://azence.io", "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(envoyMailClient.configured()).thenReturn(true);
    }

    @Test
    void emailDisabledSendsNothing() {
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.empty(), new NotifyProperties(
                "from", "inbox", false, false, false,
                "https://azence.io", "https://azence.io/dashboard",
                enabledEnvoy.envoy()));
        var delivery = dispatcher.dispatch(cmd());
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.SKIPPED);
        verify(envoyMailClient, never()).sendTemplate(any(), any());
        verify(envoyMailClient, never()).sendLegacyHtml(any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void slugConfiguredUsesTemplate() {
        when(envoyMailClient.sendTemplate(any(), any())).thenReturn(result());
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.withOtpFr(), enabledEnvoy);
        dispatcher.dispatch(cmd());
        verify(envoyMailClient).sendTemplate(eq("azence-otp-fr"), any());
        verify(envoyMailClient, never()).sendLegacyHtml(any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void emptySlugWithEnvoyUsesLegacyHtml() {
        when(envoyMailClient.sendLegacyHtml(any())).thenReturn(result());
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.empty(), enabledEnvoy);
        dispatcher.dispatch(cmd());
        verify(envoyMailClient).sendLegacyHtml(any());
        verify(envoyMailClient, never()).sendTemplate(any(), any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void envoyNotConfiguredUsesSmtp() {
        var dispatcher = dispatcher(Optional.empty(), EnvoyTemplateSlugsFixtures.empty(), enabledEnvoy);
        dispatcher.dispatch(cmd());
        verify(emailSender).send("user@test.com", "Code", "Corps", null);
        verify(envoyMailClient, never()).sendLegacyHtml(any());
    }

    @Test
    void configFallbackWithEnvoyUsesLegacyHtml() {
        when(envoyMailClient.sendTemplate(any(), any()))
                .thenThrow(new EnvoyMailException(404, EnvoyMailException.Kind.CONFIGURATION, "missing slug"));
        when(envoyMailClient.sendLegacyHtml(any())).thenReturn(result());
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.withOtpFr(), new NotifyProperties(
                "from", "inbox", true, false, true,
                "https://azence.io", "https://azence.io/dashboard",
                enabledEnvoy.envoy()));
        dispatcher.dispatch(cmd());
        verify(envoyMailClient).sendLegacyHtml(any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void recipientRemovedNeverFallsBack() {
        when(envoyMailClient.sendTemplate(any(), any()))
                .thenThrow(new EnvoyMailException(422, EnvoyMailException.Kind.RECIPIENT_REMOVED, "recipient removed"));
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.withOtpFr(), enabledEnvoy);
        var delivery = dispatcher.dispatch(cmd());
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        verify(envoyMailClient, never()).sendLegacyHtml(any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void serverErrorAfterRetriesDoesNotFallBack() {
        when(envoyMailClient.sendTemplate(any(), any()))
                .thenThrow(new EnvoyMailException(503, EnvoyMailException.Kind.SERVER, "down"));
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.withOtpFr(), enabledEnvoy);
        var delivery = dispatcher.dispatch(cmd());
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        verify(envoyMailClient, never()).sendLegacyHtml(any());
    }

    @Test
    void idempotencyConflictDoesNotFallBack() {
        when(envoyMailClient.sendTemplate(any(), any()))
                .thenThrow(new EnvoyMailException(409, EnvoyMailException.Kind.IDEMPOTENCY_CONFLICT, "conflict"));
        var dispatcher = dispatcher(Optional.of(envoyMailClient), EnvoyTemplateSlugsFixtures.withOtpFr(), enabledEnvoy);
        var delivery = dispatcher.dispatch(cmd());
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        verify(envoyMailClient, never()).sendLegacyHtml(any());
    }

    private TemplateEmailDispatcher dispatcher(
            Optional<EnvoyMailClient> envoy,
            EnvoyTemplateSlugs slugs,
            NotifyProperties properties
    ) {
        return new TemplateEmailDispatcher(
                deliveryRepository,
                emailSender,
                envoy,
                new EnvoyTemplateRegistry(slugs),
                properties
        );
    }

    private static TemplateEmailCommand cmd() {
        return TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .idempotencyKey("otp:uid:challenge")
                .legacy("Code", "Corps")
                .build();
    }

    private static EnvoySendResult result() {
        return new EnvoySendResult("msg_1", "queued", "azence-otp-fr", "1", false);
    }

}