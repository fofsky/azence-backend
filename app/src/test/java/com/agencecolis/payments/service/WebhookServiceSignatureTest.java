package com.agencecolis.payments.service;

import com.agencecolis.payments.config.StripeProperties;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.StripeEventRepository;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.stripe.StripeClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookServiceSignatureTest {

    @Mock
    private StripeClient stripeClient;
    @Mock
    private StripeProperties stripeProperties;
    @Mock
    private StripeEventRepository stripeEventRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private ConnectAccountRepository connectAccountRepository;
    @Mock
    private ChargeRepository chargeRepository;
    @Mock
    private com.agencecolis.payments.messaging.PaymentEventPublisher eventPublisher;
    @Mock
    private PromoService promoService;
    @Mock
    private StripeWebhookEmailService stripeWebhookEmailService;

    @InjectMocks
    private WebhookService webhookService;

    @Test
    void rejectsInvalidSignatureWhenSecretConfigured() throws com.stripe.exception.SignatureVerificationException {
        when(stripeProperties.webhookSecret()).thenReturn("whsec_test");
        org.mockito.Mockito.doThrow(new com.stripe.exception.SignatureVerificationException("invalid", "sig"))
                .when(stripeClient).constructEvent("{}", "sig", "whsec_test");
        assertThrows(BadRequestException.class, () -> webhookService.handle("{}", "sig"));
    }
}