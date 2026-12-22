package com.agencecolis.payments.service;

import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.repo.CardExpiryNotificationRepository;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.platform.mail.MailLocale;
import com.agencecolis.platform.mail.MailLocaleResolver;
import com.agencecolis.platform.mail.MailVariableFormatter;
import com.agencecolis.platform.mail.StripeMailRuntime;
import com.agencecolis.platform.mail.TransactionalMailCommand;
import com.agencecolis.platform.mail.TransactionalMailEvents;
import com.agencecolis.platform.mail.TransactionalMailPort;
import com.stripe.StripeClient;
import com.stripe.model.PaymentMethod;
import com.stripe.param.CustomerPaymentMethodListParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeCardExpiringScanner {

    private static final int CUSTOMER_PAGE_SIZE = 100;
    private static final long STRIPE_PM_PAGE_SIZE = 100L;

    private final StripeClient stripeClient;
    private final CustomerRepository customerRepository;
    private final CardExpiryNotificationRepository cardExpiryNotificationRepository;
    private final TransactionalMailPort transactionalMailPort;
    private final UserRepository userRepository;
    private final PaymentsProperties paymentsProperties;
    private final StripeMailRuntime stripeMailRuntime;

    public int scanAndNotify() {
        YearMonth target = YearMonth.now(ZoneId.of("UTC")).plusMonths(1);
        int sent = 0;
        int page = 0;
        Page<Customer> batch;
        do {
            batch = customerRepository.findAll(PageRequest.of(page, CUSTOMER_PAGE_SIZE));
            for (Customer customer : batch.getContent()) {
                try {
                    sent += scanCustomer(customer, target);
                } catch (Exception ex) {
                    log.warn("Card expiring scan failed for provider {}: {}", customer.getProviderId(), ex.getMessage());
                }
            }
            page++;
        } while (batch.hasNext());
        return sent;
    }

    private int scanCustomer(Customer customer, YearMonth target) throws Exception {
        if (customer.getStripeCustomerId() == null || customer.getStripeCustomerId().isBlank()) {
            return 0;
        }
        UUID providerId = customer.getProviderId();
        User user = userRepository.findById(providerId).orElse(null);
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return 0;
        }
        String portal = paymentsProperties.portalReturnUrl();
        if (!stripeMailRuntime.allowsCustomerFacingUrl(portal, "PAYMENTS_PORTAL_RETURN_URL")) {
            return 0;
        }
        int sent = 0;
        String startingAfter = null;
        while (true) {
            CustomerPaymentMethodListParams.Builder params = CustomerPaymentMethodListParams.builder()
                    .setType(CustomerPaymentMethodListParams.Type.CARD)
                    .setLimit(STRIPE_PM_PAGE_SIZE);
            if (startingAfter != null) {
                params.setStartingAfter(startingAfter);
            }
            var methods = stripeClient.customers().paymentMethods().list(
                    customer.getStripeCustomerId(),
                    params.build()
            );
            if (methods.getData() == null || methods.getData().isEmpty()) {
                break;
            }
            for (PaymentMethod method : methods.getData()) {
                sent += notifyIfExpiring(method, target, providerId, user);
            }
            if (!Boolean.TRUE.equals(methods.getHasMore())) {
                break;
            }
            startingAfter = methods.getData().getLast().getId();
        }
        return sent;
    }

    private int notifyIfExpiring(PaymentMethod method, YearMonth target, UUID providerId, User user) {
        if (method.getCard() == null) {
            return 0;
        }
        long year = method.getCard().getExpYear();
        long month = method.getCard().getExpMonth();
        if (year != target.getYear() || month != target.getMonthValue()) {
            return 0;
        }
        if (cardExpiryNotificationRepository.existsByAgencyIdAndPaymentMethodIdAndExpYearAndExpMonth(
                providerId, method.getId(), (int) year, (int) month)) {
            return 0;
        }
        MailLocale locale = transactionalMailPort.resolveSendLocale(
                TransactionalMailEvents.CARD_EXPIRING,
                MailLocaleResolver.recipientDefault()
        );
        String idem = "card-expiring:" + providerId + ":" + method.getId() + ":" + year + "-" + month;
        TransactionalMailCommand command = TransactionalMailCommand.builder(
                        TransactionalMailEvents.CARD_EXPIRING, user.getEmail())
                .locale(locale)
                .variable("prenom", MailVariableFormatter.greetingName(user.getDisplayName(), locale))
                .variable("marque_carte", MailVariableFormatter.textOrEmpty(method.getCard().getBrand()))
                .variable("derniers_chiffres", MailVariableFormatter.textOrEmpty(method.getCard().getLast4()))
                .variable("mois_expiration", (int) month)
                .variable("annee_expiration", (int) year)
                .variable("lien", paymentsProperties.portalReturnUrl())
                .tag("agency_id", providerId.toString())
                .idempotencyKey(idem)
                .legacy("Carte qui expire", "Votre carte expire bientôt.")
                .build();
        transactionalMailPort.dispatch(command);
        cardExpiryNotificationRepository.record(providerId, method.getId(), (int) year, (int) month);
        return 1;
    }
}
