package com.agencecolis.payments.service;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.domain.StripeEvent;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.StripeMailRuntime;
import com.agencecolis.platform.mail.TransactionalMailCommand;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.agencecolis.platform.mail.TransactionalMailResult;
import com.stripe.StripeClient;
import com.stripe.model.Event;
import com.stripe.model.Payout;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StripeWebhookPayoutTest {

    @Mock
    private TransactionalMailPort mailPort;
    @Mock
    private StripeMailRuntime stripeMailRuntime;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ConnectService connectService;
    @Mock
    private ConnectAccountRepository connectAccountRepository;
    @Mock
    private StripeClient stripeClient;

    private StripeWebhookEmailService service;
    private UUID providerId;
    private StripeEvent persisted;

    @BeforeEach
    void setUp() {
        providerId = UUID.randomUUID();
        PaymentsProperties payments = new PaymentsProperties(
                "https://ok", "https://cancel", "https://portal", "https://refresh", "https://return",
                java.util.List.of("https://www.azence.io"),
                0, "USD", Map.of()
        );
        service = new StripeWebhookEmailService(
                mailPort,
                stripeMailRuntime,
                payments,
                customerRepository,
                userRepository,
                connectService,
                connectAccountRepository,
                stripeClient
        );
        persisted = new StripeEvent("evt_1", "payout.paid", Instant.now(), false, "po_1");
        when(stripeMailRuntime.stripeEmailsEnabled()).thenReturn(true);
        when(stripeMailRuntime.allowsCustomerFacingUrl(any(), any())).thenReturn(true);
        when(mailPort.resolveSendLocale(any(), any())).thenReturn(MailLocale.FR);
        when(mailPort.dispatch(any())).thenReturn(new TransactionalMailResult("SENT", "msg"));
    }

    @Test
    void payoutPaidResolvesAgencyFromEventAccount() {
        String connectId = "acct_connect";
        Event event = payoutEvent(connectId, "payout.paid");
        Payout payout = payout("po_1", 5000L, "eur");

        ConnectAccount row = new ConnectAccount(UUID.randomUUID(), providerId, connectId, "enabled");
        when(connectAccountRepository.findByStripeAccountId(connectId)).thenReturn(Optional.of(row));
        stubRecipient();

        service.dispatchIfEnabled(event, payout, persisted);

        assertThat(persisted.getEmailStatus()).isEqualTo("sent");
        ArgumentCaptor<TransactionalMailCommand> captor = ArgumentCaptor.forClass(TransactionalMailCommand.class);
        verify(mailPort).dispatch(captor.capture());
        assertThat(captor.getValue().tags()).containsEntry("agency_id", providerId.toString());
        assertThat(captor.getValue().idempotencyKey()).contains("po_1");
    }

    @Test
    void unknownConnectAccountSendsNothing() {
        Event event = payoutEvent("acct_unknown", "payout.paid");
        Payout payout = payout("po_2", 1000L, "usd");
        when(connectAccountRepository.findByStripeAccountId("acct_unknown")).thenReturn(Optional.empty());

        service.dispatchIfEnabled(event, payout, persisted);

        assertThat(persisted.getEmailStatus()).isEqualTo("na");
        verify(mailPort, never()).dispatch(any());
    }

    @Test
    void stripeFlagFalseSkipsWithoutDispatch() {
        when(stripeMailRuntime.stripeEmailsEnabled()).thenReturn(false);
        Event event = payoutEvent("acct_connect", "payout.paid");
        service.dispatchIfEnabled(event, payout("po_3", 1000L, "usd"), persisted);
        assertThat(persisted.getEmailStatus()).isEqualTo("skipped");
        verify(mailPort, never()).dispatch(any());
    }

    private void stubRecipient() {
        User user = new User(providerId, "owner@test.com", Role.PROVIDER, null, "FR", null, Instant.now());
        user.setDisplayName("Marie");
        when(userRepository.findById(providerId)).thenReturn(Optional.of(user));
    }

    private static Event payoutEvent(String account, String type) {
        Event event = new Event();
        event.setId("evt_test");
        event.setType(type);
        event.setAccount(account);
        return event;
    }

    private static Payout payout(String id, long amount, String currency) {
        Payout payout = new Payout();
        payout.setId(id);
        payout.setAmount(amount);
        payout.setCurrency(currency);
        payout.setArrivalDate(Instant.now().getEpochSecond());
        return payout;
    }
}
