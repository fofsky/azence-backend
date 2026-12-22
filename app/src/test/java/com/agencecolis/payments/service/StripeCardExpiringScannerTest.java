package com.agencecolis.payments.service;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.StripeMailRuntime;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.agencecolis.platform.mail.TransactionalMailResult;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.repo.CardExpiryNotificationRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.platform.identity.Role;
import com.stripe.StripeClient;
import com.stripe.model.PaymentMethod;
import com.stripe.model.PaymentMethod.Card;
import com.stripe.model.StripeCollection;
import com.stripe.param.CustomerPaymentMethodListParams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripeCardExpiringScannerTest {

    @Mock
    private StripeClient stripeClient;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CardExpiryNotificationRepository cardExpiryNotificationRepository;
    @Mock
    private TransactionalMailPort transactionalMailPort;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PaymentsProperties paymentsProperties;
    @Mock
    private StripeMailRuntime stripeMailRuntime;

    @InjectMocks
    private StripeCardExpiringScanner scanner;

    @Test
    void sendsOncePerAgencyCardAndExpiryMonth() throws Exception {
        UUID providerId = UUID.randomUUID();
        YearMonth target = YearMonth.now(ZoneId.of("UTC")).plusMonths(1);
        Customer customer = new Customer(UUID.randomUUID(), providerId, "cus_123");
        when(customerRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customer)))
                .thenReturn(Page.empty());
        when(stripeMailRuntime.allowsCustomerFacingUrl(any(), any())).thenReturn(true);
        when(transactionalMailPort.resolveSendLocale(any(), any())).thenReturn(MailLocale.FR);
        when(transactionalMailPort.dispatch(any())).thenReturn(new TransactionalMailResult("SENT", "msg"));
        when(cardExpiryNotificationRepository.existsByAgencyIdAndPaymentMethodIdAndExpYearAndExpMonth(
                eq(providerId), eq("pm_1"), eq(target.getYear()), eq(target.getMonthValue())))
                .thenReturn(false);

        User user = new User(providerId, "owner@test.com", Role.PROVIDER, null, "FR", null, Instant.now());
        user.setDisplayName("Marie");
        when(userRepository.findById(providerId)).thenReturn(Optional.of(user));
        when(paymentsProperties.portalReturnUrl()).thenReturn("https://portal");

        PaymentMethod method = mock(PaymentMethod.class);
        Card card = mock(Card.class);
        when(method.getId()).thenReturn("pm_1");
        when(method.getCard()).thenReturn(card);
        when(card.getExpMonth()).thenReturn((long) target.getMonthValue());
        when(card.getExpYear()).thenReturn((long) target.getYear());
        when(card.getBrand()).thenReturn("visa");
        when(card.getLast4()).thenReturn("4242");

        @SuppressWarnings("unchecked")
        StripeCollection<PaymentMethod> collection = mock(StripeCollection.class);
        when(collection.getData()).thenReturn(List.of(method));
        when(collection.getHasMore()).thenReturn(false);
        com.stripe.service.CustomerService customerService = mock(com.stripe.service.CustomerService.class);
        com.stripe.service.CustomerPaymentMethodService paymentMethodService = mock(com.stripe.service.CustomerPaymentMethodService.class);
        when(stripeClient.customers()).thenReturn(customerService);
        when(customerService.paymentMethods()).thenReturn(paymentMethodService);
        when(paymentMethodService.list(eq("cus_123"), any(CustomerPaymentMethodListParams.class))).thenReturn(collection);

        scanner.scanAndNotify();

        verify(transactionalMailPort).dispatch(any());
        verify(cardExpiryNotificationRepository).record(providerId, "pm_1", target.getYear(), target.getMonthValue());
    }

    @Test
    void skipsUnknownAgencyWithoutEmail() {
        UUID providerId = UUID.randomUUID();
        Customer customer = new Customer(UUID.randomUUID(), providerId, "cus_123");
        when(customerRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customer)))
                .thenReturn(Page.empty());
        when(userRepository.findById(providerId)).thenReturn(Optional.empty());

        scanner.scanAndNotify();

        verify(transactionalMailPort, never()).dispatch(any());
    }

    @Test
    void continuesAfterStripeErrorOnOneCustomer() throws Exception {
        UUID okProvider = UUID.randomUUID();
        UUID failProvider = UUID.randomUUID();
        Customer ok = new Customer(UUID.randomUUID(), okProvider, "cus_ok");
        Customer fail = new Customer(UUID.randomUUID(), failProvider, "cus_fail");
        when(customerRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(fail, ok)))
                .thenReturn(Page.empty());
        when(stripeMailRuntime.allowsCustomerFacingUrl(any(), any())).thenReturn(true);
        when(userRepository.findById(okProvider)).thenReturn(Optional.of(
                new User(okProvider, "ok@test.com", Role.PROVIDER, null, "US", null, Instant.now())));
        when(userRepository.findById(failProvider)).thenReturn(Optional.of(
                new User(failProvider, "fail@test.com", Role.PROVIDER, null, "US", null, Instant.now())));
        when(paymentsProperties.portalReturnUrl()).thenReturn("https://portal");

        com.stripe.service.CustomerService customerService = mock(com.stripe.service.CustomerService.class);
        com.stripe.service.CustomerPaymentMethodService paymentMethodService = mock(com.stripe.service.CustomerPaymentMethodService.class);
        when(stripeClient.customers()).thenReturn(customerService);
        when(customerService.paymentMethods()).thenReturn(paymentMethodService);
        when(paymentMethodService.list(eq("cus_fail"), any(CustomerPaymentMethodListParams.class)))
                .thenThrow(new RuntimeException("stripe down"));
        @SuppressWarnings("unchecked")
        StripeCollection<PaymentMethod> empty = mock(StripeCollection.class);
        when(empty.getData()).thenReturn(List.of());
        when(paymentMethodService.list(eq("cus_ok"), any(CustomerPaymentMethodListParams.class))).thenReturn(empty);

        scanner.scanAndNotify();

        verify(transactionalMailPort, never()).dispatch(any());
    }
}