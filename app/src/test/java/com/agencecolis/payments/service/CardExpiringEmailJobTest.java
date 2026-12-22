package com.agencecolis.payments.service;

import com.agencecolis.platform.mail.StripeMailRuntime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardExpiringEmailJobTest {

    @Mock
    private StripeMailRuntime stripeMailRuntime;
    @Mock
    private StripeCardExpiringScanner scanner;

    @InjectMocks
    private CardExpiringEmailJob job;

    @Test
    void doesNotScanWhenStripeEnvoyFlagIsFalse() {
        when(stripeMailRuntime.stripeEmailsEnabled()).thenReturn(false);
        job.scanExpiringCards();
        verify(scanner, never()).scanAndNotify();
    }
}
