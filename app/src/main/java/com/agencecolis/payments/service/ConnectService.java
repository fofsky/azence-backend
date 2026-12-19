package com.agencecolis.payments.service;

import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.web.dto.ConnectLinkResponse;
import com.agencecolis.payments.web.dto.ConnectStatusResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.net.RequestOptions;
import com.stripe.model.v2.core.Account;
import com.stripe.param.AccountLinkCreateParams;
import com.stripe.param.v2.core.AccountCreateParams;
import com.stripe.param.v2.core.AccountRetrieveParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConnectService {

    private static final String CONNECT_API_VERSION = "2026-10-28.preview";

    private final StripeClient stripeClient;
    private final PaymentsProperties paymentsProperties;
    private final ConnectAccountRepository connectAccountRepository;
    private final PromoService promoService;

    @Transactional
    public ConnectLinkResponse createAccountLink(JwtPrincipal principal) {
        requireProvider(principal);
        ConnectAccount account = ensureAccount(principal);
        try {
            var link = stripeClient.accountLinks().create(AccountLinkCreateParams.builder()
                    .setAccount(account.getStripeAccountId())
                    .setRefreshUrl(paymentsProperties.connectRefreshUrl())
                    .setReturnUrl(paymentsProperties.connectReturnUrl())
                    .setType(AccountLinkCreateParams.Type.ACCOUNT_ONBOARDING)
                    .build());
            return new ConnectLinkResponse(link.getUrl(), account.getStatus());
        } catch (StripeException ex) {
            throw new BadRequestException("Unable to create Connect account link: " + ex.getMessage());
        }
    }

    @Transactional
    public ConnectStatusResponse status(JwtPrincipal principal) {
        requireProvider(principal);
        ConnectAccount account = connectAccountRepository.findByProviderId(principal.id())
                .orElseThrow(() -> new NotFoundException("Connect account not found."));
        String previous = account.getStatus();
        String refreshed = refreshStatus(account);
        if (!refreshed.equals(previous)) {
            account.updateStatus(refreshed);
        }
        if (!"active".equalsIgnoreCase(previous) && "active".equalsIgnoreCase(refreshed)) {
            promoService.grantOnFirstConnect(principal.id());
        }
        return new ConnectStatusResponse(account.getStripeAccountId(), account.getStatus());
    }

    private ConnectAccount ensureAccount(JwtPrincipal principal) {
        return connectAccountRepository.findByProviderId(principal.id()).orElseGet(() -> {
            try {
                var stripeAccount = stripeClient.v2().core().accounts().create(expressAccount(principal), previewOptions());
                return connectAccountRepository.save(new ConnectAccount(
                        UUID.randomUUID(),
                        principal.id(),
                        stripeAccount.getId(),
                        "pending"
                ));
            } catch (StripeException ex) {
                throw new BadRequestException("Unable to create Connect account: " + ex.getMessage());
            }
        });
    }

    private static AccountCreateParams expressAccount(JwtPrincipal principal) {
        return AccountCreateParams.builder()
                .setContactEmail(principal.email())
                .setDashboard(AccountCreateParams.Dashboard.EXPRESS)
                .setIdentity(AccountCreateParams.Identity.builder()
                        .setCountry("US")
                        .build())
                .setDefaults(AccountCreateParams.Defaults.builder()
                        .setResponsibilities(AccountCreateParams.Defaults.Responsibilities.builder()
                                .setFeesCollector(AccountCreateParams.Defaults.Responsibilities.FeesCollector.STRIPE)
                                .setLossesCollector(AccountCreateParams.Defaults.Responsibilities.LossesCollector.STRIPE)
                                .build())
                        .build())
                .setConfiguration(AccountCreateParams.Configuration.builder()
                        .setMerchant(AccountCreateParams.Configuration.Merchant.builder()
                                .setCapabilities(AccountCreateParams.Configuration.Merchant.Capabilities.builder()
                                        .setCardPayments(AccountCreateParams.Configuration.Merchant.Capabilities.CardPayments.builder()
                                                .setRequested(true)
                                                .build())
                                        .build())
                                .build())
                        .setRecipient(AccountCreateParams.Configuration.Recipient.builder()
                                .setCapabilities(AccountCreateParams.Configuration.Recipient.Capabilities.builder()
                                        .setStripeBalance(AccountCreateParams.Configuration.Recipient.Capabilities.StripeBalance.builder()
                                                .setStripeTransfers(AccountCreateParams.Configuration.Recipient.Capabilities.StripeBalance.StripeTransfers.builder()
                                                        .setRequested(true)
                                                        .build())
                                                .build())
                                        .build())
                                .build())
                        .build())
                .putMetadata("providerId", principal.id().toString())
                .build();
    }

    private String refreshStatus(ConnectAccount account) {
        try {
            Account stripeAccount = stripeClient.v2().core().accounts().retrieve(
                    account.getStripeAccountId(),
                    AccountRetrieveParams.builder()
                            .addInclude(AccountRetrieveParams.Include.CONFIGURATION__MERCHANT)
                            .addInclude(AccountRetrieveParams.Include.CONFIGURATION__RECIPIENT)
                            .addInclude(AccountRetrieveParams.Include.REQUIREMENTS)
                            .build(),
                    previewOptions());
            return statusOf(stripeAccount);
        } catch (StripeException ex) {
            return account.getStatus();
        }
    }

    private static String statusOf(Account account) {
        if ("active".equals(cardPaymentsStatus(account)) && "active".equals(transfersStatus(account))) {
            return "active";
        }
        if (account.getRequirements() != null
                && account.getRequirements().getEntries() != null
                && !account.getRequirements().getEntries().isEmpty()) {
            return "restricted";
        }
        return "pending";
    }

    private static String cardPaymentsStatus(Account account) {
        if (account.getConfiguration() == null
                || account.getConfiguration().getMerchant() == null
                || account.getConfiguration().getMerchant().getCapabilities() == null
                || account.getConfiguration().getMerchant().getCapabilities().getCardPayments() == null) {
            return null;
        }
        return account.getConfiguration().getMerchant().getCapabilities().getCardPayments().getStatus();
    }

    private static String transfersStatus(Account account) {
        if (account.getConfiguration() == null
                || account.getConfiguration().getRecipient() == null
                || account.getConfiguration().getRecipient().getCapabilities() == null
                || account.getConfiguration().getRecipient().getCapabilities().getStripeBalance() == null
                || account.getConfiguration().getRecipient().getCapabilities().getStripeBalance().getStripeTransfers() == null) {
            return null;
        }
        return account.getConfiguration().getRecipient().getCapabilities().getStripeBalance().getStripeTransfers().getStatus();
    }

    private static RequestOptions previewOptions() {
        return RequestOptions.RequestOptionsBuilder.unsafeSetStripeVersionOverride(
                RequestOptions.builder(),
                CONNECT_API_VERSION
        ).build();
    }

    private static void requireProvider(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
    }
}
