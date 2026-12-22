package com.agencecolis.notification.mail;

import com.agencecolis.notification.config.EnvoyTemplateSlugs;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.repo.DeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TemplateEmailDispatcherTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private EmailSender emailSender;
    @Mock
    private EnvoyMailClient envoyMailClient;

    private TemplateEmailDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        NotifyProperties properties = new NotifyProperties(
                "from",
                "inbox",
                true,
                false,
                false,
                "https://azence.io",
                "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.empty());
        dispatcher = new TemplateEmailDispatcher(
                deliveryRepository,
                emailSender,
                Optional.of(envoyMailClient),
                registry,
                properties
        );
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(envoyMailClient.configured()).thenReturn(true);
    }

    @Test
    void emailDisabledSkipsWithoutCallingEnvoy() {
        NotifyProperties disabled = new NotifyProperties(
                "from", "inbox", false, false, false,
                "https://azence.io", "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        dispatcher = new TemplateEmailDispatcher(
                deliveryRepository, emailSender, Optional.of(envoyMailClient),
                new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFr()), disabled);
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        TemplateEmailCommand command = otpCommand();
        var delivery = dispatcher.dispatch(command);
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.SKIPPED);
        verify(envoyMailClient, never()).sendTemplate(any(), any());
    }

    @Test
    void concurrentInsertUsesExistingDelivery() {
        TemplateEmailCommand command = otpCommand();
        Delivery existing = new Delivery(
                java.util.UUID.randomUUID(),
                "otp",
                AzenceEmailEvent.OTP.name(),
                "user@test.com",
                DeliveryStatus.PENDING,
                java.time.Instant.now(),
                null,
                null,
                null,
                "hash",
                null
        );
        when(deliveryRepository.saveAndFlush(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate"));
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existing));
        when(envoyMailClient.sendLegacyHtml(any())).thenReturn(
                new EnvoySendResult("msg_1", "queued", null, null, false));
        dispatcher.dispatch(command);
        verify(deliveryRepository, org.mockito.Mockito.times(2))
                .findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any());
    }

    @Test
    void emptySlugWithEnvoyUsesLegacyHtml() {
        when(envoyMailClient.sendLegacyHtml(any())).thenReturn(
                new EnvoySendResult("msg_1", "queued", null, null, false));
        TemplateEmailCommand command = otpCommand();
        dispatcher.dispatch(command);
        verify(envoyMailClient).sendLegacyHtml(command);
        verify(envoyMailClient, never()).sendTemplate(any(), any());
        verify(emailSender, never()).send(any(), any(), any(), any());
    }

    @Test
    void envoyTemplateUsedWhenSlugConfigured() {
        dispatcher = new TemplateEmailDispatcher(
                deliveryRepository,
                emailSender,
                Optional.of(envoyMailClient),
                new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFr()),
                new NotifyProperties(
                        "from", "inbox", true, false, false,
                        "https://azence.io", "https://azence.io/dashboard",
                        new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
                ));
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(deliveryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(envoyMailClient.configured()).thenReturn(true);
        when(envoyMailClient.sendTemplate(any(), any())).thenReturn(
                new EnvoySendResult("msg_1", "queued", "azence-otp-fr", "1", false));

        dispatcher.dispatch(otpCommand());

        ArgumentCaptor<String> slug = ArgumentCaptor.forClass(String.class);
        verify(envoyMailClient).sendTemplate(slug.capture(), any());
        assertThat(slug.getValue()).isEqualTo("azence-otp-fr");
        verify(emailSender, never()).send(any(), any(), any());
    }

    private static TemplateEmailCommand otpCommand() {
        return TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "user@test.com")
                .variable("prenom", "à vous")
                .variable("code", "123456")
                .variable("duree_minutes", 10)
                .idempotencyKey("otp:uid:challenge")
                .legacy("Code", "Corps")
                .build();
    }

}