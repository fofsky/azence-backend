package com.agencecolis.notification.mail;

import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.TransactionalMailCommand;
import com.agencecolis.platform.mail.TransactionalMailEvents;
import com.agencecolis.platform.mail.TransactionalMailResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionalMailAdapterTest {

    @Mock
    private TemplateEmailDispatcher dispatcher;

    @Test
    void mapsPortCommandToDispatcherAndKeepsIdempotencyKey() {
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(EnvoyTemplateSlugsFixtures.withOtpFr());
        TransactionalMailAdapter adapter = new TransactionalMailAdapter(dispatcher, registry);
        Delivery delivery = new Delivery(
                UUID.randomUUID(), "otp", "OTP", "user@test.com",
                DeliveryStatus.SENT, Instant.now(), null, "azence-otp-fr", "1", "hash", "msg_1"
        );
        when(dispatcher.dispatch(any())).thenReturn(delivery);

        TransactionalMailResult result = adapter.dispatch(TransactionalMailCommand.builder(
                        TransactionalMailEvents.OTP, "user@test.com")
                .locale(MailLocale.EN)
                .variable("code", "123456")
                .idempotencyKey("otp:uid:challenge")
                .legacy("Code", "Corps")
                .build());

        ArgumentCaptor<TemplateEmailCommand> captor = ArgumentCaptor.forClass(TemplateEmailCommand.class);
        verify(dispatcher).dispatch(captor.capture());
        assertThat(captor.getValue().idempotencyKey()).isEqualTo("otp:uid:challenge");
        assertThat(captor.getValue().locale()).isEqualTo(AzenceEmailLocale.FR);
        assertThat(result.status()).isEqualTo("SENT");
        assertThat(adapter.resolveSendLocale(TransactionalMailEvents.OTP, MailLocale.EN)).isEqualTo(MailLocale.FR);
    }
}
