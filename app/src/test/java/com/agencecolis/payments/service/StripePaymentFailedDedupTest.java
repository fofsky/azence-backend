package com.agencecolis.payments.service;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.notification.config.EnvoyTemplateSlugs;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.notification.mail.EnvoyMailClient;
import com.agencecolis.notification.mail.EnvoySendResult;
import com.agencecolis.notification.mail.EnvoyTemplateRegistry;
import com.agencecolis.notification.mail.TemplateEmailDispatcher;
import com.agencecolis.notification.mail.TransactionalMailAdapter;
import com.agencecolis.notification.repo.DeliveryRepository;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.StripeEvent;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.mail.StripeMailRuntime;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.stripe.StripeClient;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.InvoicePayment;
import com.stripe.model.InvoicePaymentCollection;
import com.stripe.model.PaymentIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StripePaymentFailedDedupTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private EmailSender emailSender;
    @Mock
    private EnvoyMailClient envoyMailClient;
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
    @Mock
    private StripeMailRuntime stripeMailRuntime;

    private StripeWebhookEmailService service;
    private UUID providerId;
    private final Map<String, Delivery> deliveries = new HashMap<>();

    @BeforeEach
    void setUp() {
        providerId = UUID.randomUUID();
        NotifyProperties notify = new NotifyProperties(
                "from", "inbox", true, true, false,
                "https://azence.io", "https://azence.io/dashboard",
                new NotifyProperties.Envoy("https://envoy.example.com/api/v1", "key", "")
        );
        EnvoyTemplateSlugs slugs = new EnvoyTemplateSlugs(
                "", "", "", "", "", "", "", "", "", "",
                "", "", "", "", "", "", "", "", "pay-failed-fr", "",
                "", "", "", "", "", "", "", "", "", "",
                "", "", "", "", "", ""
        );
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(slugs);
        TemplateEmailDispatcher dispatcher = new TemplateEmailDispatcher(
                deliveryRepository,
                emailSender,
                Optional.of(envoyMailClient),
                registry,
                notify
        );
        TransactionalMailPort mailPort = new TransactionalMailAdapter(dispatcher, registry);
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
        when(stripeMailRuntime.stripeEmailsEnabled()).thenReturn(true);
        when(stripeMailRuntime.allowsCustomerFacingUrl(any(), any())).thenReturn(true);
        when(envoyMailClient.configured()).thenReturn(true);
        when(envoyMailClient.sendTemplate(any(), any())).thenReturn(
                new EnvoySendResult("msg_1", "queued", "pay-failed-fr", "1", false));
        when(deliveryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Delivery d = inv.getArgument(0);
            String key = d.getAzenceEvent() + "|" + d.getRecipient() + "|" + d.getIdempotencyKeyHash();
            deliveries.put(key, d);
            return d;
        });
        when(deliveryRepository.findByAzenceEventAndRecipientAndIdempotencyKeyHash(any(), any(), any()))
                .thenAnswer(inv -> {
                    String event = inv.getArgument(0);
                    String recipient = inv.getArgument(1);
                    String hash = inv.getArgument(2);
                    return Optional.ofNullable(deliveries.get(event + "|" + recipient + "|" + hash));
                });
        User user = new User(providerId, "owner@test.com", Role.PROVIDER, null, "FR", null, Instant.now());
        user.setDisplayName("Marie");
        when(userRepository.findById(providerId)).thenReturn(Optional.of(user));
    }

    @Test
    void invoiceThenPaymentIntentTriggersEnvoyOnlyOnce() {
        StripeEvent persisted = new StripeEvent("evt", "invoice.payment_failed", Instant.now(), false, "in_1");
        Invoice invoice = invoiceWithPi("pi_shared");
        PaymentIntent intent = paymentIntentFailed("pi_shared", "cus_1");
        service.dispatchIfEnabled(event("invoice.payment_failed"), invoice, persisted);
        service.dispatchIfEnabled(event("payment_intent.payment_failed"), intent, persisted);
        verify(envoyMailClient, times(1)).sendTemplate(any(), any());
    }

    @Test
    void paymentIntentThenInvoiceTriggersEnvoyOnlyOnce() {
        StripeEvent persisted = new StripeEvent("evt", "payment_intent.payment_failed", Instant.now(), false, "pi_2");
        Invoice invoice = invoiceWithPi("pi_order2");
        PaymentIntent intent = paymentIntentFailed("pi_order2", "cus_1");
        service.dispatchIfEnabled(event("payment_intent.payment_failed"), intent, persisted);
        service.dispatchIfEnabled(event("invoice.payment_failed"), invoice, persisted);
        verify(envoyMailClient, times(1)).sendTemplate(any(), any());
    }

    @Test
    void invoiceWithoutPaymentIntent_doesNotDispatch() {
        Invoice invoice = new Invoice();
        invoice.setId("in_no_pi");
        invoice.setCustomer("cus_1");
        invoice.setAmountDue(1000L);
        invoice.setCurrency("eur");
        invoice.setMetadata(Map.of("providerId", providerId.toString()));
        StripeEvent persisted = new StripeEvent("evt", "invoice.payment_failed", Instant.now(), false, "in_no_pi");
        service.dispatchIfEnabled(event("invoice.payment_failed"), invoice, persisted);
        verify(envoyMailClient, never()).sendTemplate(any(), any());
    }

    @Test
    void parcelPaymentIntentWithChargeId_isIgnored() {
        PaymentIntent intent = paymentIntentFailed("pi_parcel", "cus_1");
        intent.setMetadata(Map.of(
                "chargeId", UUID.randomUUID().toString(),
                "requestId", UUID.randomUUID().toString(),
                "providerId", providerId.toString()
        ));
        StripeEvent persisted = new StripeEvent("evt", "payment_intent.payment_failed", Instant.now(), false, "pi_parcel");
        service.dispatchIfEnabled(event("payment_intent.payment_failed"), intent, persisted);
        verify(envoyMailClient, never()).sendTemplate(any(), any());
    }

    @Test
    void sharedIdempotencyKeyForBothWebhooks() {
        String key = StripeEmailIdempotency.paymentFailedForPaymentIntent("pi_key", providerId);
        Invoice invoice = invoiceWithPi("pi_key");
        PaymentIntent intent = paymentIntentFailed("pi_key", "cus_1");
        StripeEvent persisted = new StripeEvent("evt", "x", Instant.now(), false, "in");
        service.dispatchIfEnabled(event("invoice.payment_failed"), invoice, persisted);
        service.dispatchIfEnabled(event("payment_intent.payment_failed"), intent, persisted);
        assertThat(deliveries).hasSize(1);
        assertThat(deliveries.values().iterator().next().getStatus()).isEqualTo(DeliveryStatus.SENT);
        assertThat(key).contains("pi_key");
    }

    private Invoice invoiceWithPi(String piId) {
        Invoice invoice = new Invoice();
        invoice.setId("in_1");
        invoice.setCustomer("cus_1");
        invoice.setAmountDue(2000L);
        invoice.setCurrency("eur");
        invoice.setHostedInvoiceUrl("https://invoice.stripe.com/i/test");
        invoice.setMetadata(Map.of("providerId", providerId.toString()));
        InvoicePayment invoicePayment = new InvoicePayment();
        InvoicePayment.Payment payment = new InvoicePayment.Payment();
        payment.setPaymentIntent(piId);
        invoicePayment.setPayment(payment);
        InvoicePaymentCollection payments = new InvoicePaymentCollection();
        payments.setData(List.of(invoicePayment));
        invoice.setPayments(payments);
        return invoice;
    }

    private PaymentIntent paymentIntentFailed(String piId, String customerId) {
        PaymentIntent intent = new PaymentIntent();
        intent.setId(piId);
        intent.setCustomer(customerId);
        intent.setAmount(2000L);
        intent.setCurrency("eur");
        intent.setMetadata(Map.of("providerId", providerId.toString()));
        return intent;
    }

    private static Event event(String type) {
        Event event = new Event();
        event.setId("evt_test");
        event.setType(type);
        return event;
    }
}
