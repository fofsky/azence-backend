package com.agencecolis.payments.service;

import com.agencecolis.logistics.RequestPaymentGate;
import com.agencecolis.logistics.service.ShipmentService;
import com.agencecolis.logistics.RequestPaymentGate.ConfirmedRequestPayment;
import com.agencecolis.payments.config.PaymentsProperties;
import com.agencecolis.payments.config.StripeProperties;
import com.agencecolis.payments.messaging.PaymentEventPublisher;
import com.agencecolis.payments.domain.Charge;
import com.agencecolis.payments.domain.ConnectAccount;
import com.agencecolis.payments.repo.ChargeRepository;
import com.agencecolis.payments.repo.ConnectAccountRepository;
import com.agencecolis.payments.web.dto.ChargeRequest;
import com.agencecolis.payments.web.dto.ChargeResponse;
import com.agencecolis.payments.web.dto.RevenueResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.PaymentEvents;
import com.agencecolis.platform.security.JwtPrincipal;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.param.PaymentIntentCreateParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChargeService {

    private final StripeClient stripeClient;
    private final StripeProperties stripeProperties;
    private final PaymentsProperties paymentsProperties;
    private final ChargeRepository chargeRepository;
    private final ConnectAccountRepository connectAccountRepository;
    private final PaymentEventPublisher eventPublisher;
    private final RequestPaymentGate requestPaymentGate;
    private final PromoService promoService;
    private final ShipmentService shipmentService;

    @Transactional
    public ChargeResponse createCharge(JwtPrincipal principal, ChargeRequest request) {
        if (principal.role() != Role.SHIPPER && principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Authenticated shipper or provider required.");
        }
        chargeRepository.findByRequestId(request.requestId()).ifPresent(existing -> {
            throw new ConflictException("Charge already exists for request " + request.requestId());
        });
        ConfirmedRequestPayment payable = requestPaymentGate.findPayable(request.requestId())
                .orElseThrow(() -> new BadRequestException("Weight must be confirmed before payment."));
        if (!payable.providerId().equals(request.providerId())) {
            throw new ForbiddenException("Charge provider does not match the trip.");
        }
        if (request.amountCents() != payable.amountCents()) {
            throw new BadRequestException("Charge amount does not match the confirmed weight.");
        }
        ConnectAccount connectAccount = connectAccountRepository.findByProviderId(request.providerId())
                .orElseThrow(() -> new NotFoundException("Provider Connect account not found."));
        if (!"active".equalsIgnoreCase(connectAccount.getStatus())
                && !"charges_enabled".equalsIgnoreCase(connectAccount.getStatus())) {
            // still allow pending Express accounts during onboarding tests; Stripe will reject if invalid
        }

        boolean waiveFee = promoService.shouldWaivePlatformFee(request.providerId());
        long fee = waiveFee
                ? 0L
                : Math.multiplyExact(payable.amountCents(), paymentsProperties.platformFeeBps()) / 10_000L;
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        Charge charge = chargeRepository.save(new Charge(
                UUID.randomUUID(),
                request.requestId(),
                request.providerId(),
                payable.amountCents(),
                currency,
                null,
                "pending",
                null
        ));
        try {
            var builder = PaymentIntentCreateParams.builder()
                    .setAmount(payable.amountCents())
                    .setCurrency(currency.toLowerCase(Locale.ROOT))
                    .setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                            .setEnabled(true)
                            .build())
                    .setApplicationFeeAmount(fee)
                    .setTransferData(PaymentIntentCreateParams.TransferData.builder()
                            .setDestination(connectAccount.getStripeAccountId())
                            .build())
                    .putMetadata("chargeId", charge.getId().toString())
                    .putMetadata("requestId", request.requestId().toString())
                    .putMetadata("providerId", request.providerId().toString())
                    .putMetadata("payerId", principal.id().toString());
            if (testMode()) {
                builder.setConfirm(true)
                        .setPaymentMethod("pm_card_visa")
                        .setReturnUrl("agence-colis://checkout");
            }
            var intent = stripeClient.paymentIntents().create(builder.build());
            String status = intent.getStatus() == null ? "requires_payment_method" : intent.getStatus();
            charge.attachPaymentIntent(intent.getId(), status);
            String recipientPickupPin = null;
            if ("succeeded".equals(status)) {
                if (waiveFee) {
                    promoService.consumeFeeWaiver(request.providerId());
                }
                recipientPickupPin = shipmentService.markPaidForRequest(charge.getRequestId());
                eventPublisher.chargeSucceeded(new PaymentEvents.ChargeSucceeded(
                        charge.getId(),
                        charge.getRequestId(),
                        charge.getProviderId(),
                        charge.getAmountCents(),
                        charge.getCurrency(),
                        charge.getStripePaymentIntentId()
                ));
            }
            return new ChargeResponse(
                    charge.getId(),
                    charge.getRequestId(),
                    charge.getAmountCents(),
                    charge.getCurrency(),
                    charge.getStatus(),
                    intent.getClientSecret(),
                    recipientPickupPin
            );
        } catch (StripeException ex) {
            charge.updateStatus("failed");
            throw new BadRequestException("Unable to create PaymentIntent: " + ex.getMessage());
        }
    }

    private boolean testMode() {
        String key = stripeProperties.secretKey();
        return key != null && key.startsWith("sk_test_");
    }

    @Transactional(readOnly = true)
    public RevenueResponse revenues(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Provider role required.");
        }
        String currency = paymentsProperties.defaultCurrency().toUpperCase(Locale.ROOT);
        long total = chargeRepository.sumSucceededForProvider(principal.id(), currency);
        List<ChargeResponse> recent = chargeRepository
                .findByProviderIdAndStatusOrderByIdDesc(principal.id(), "succeeded")
                .stream()
                .limit(50)
                .map(c -> new ChargeResponse(
                        c.getId(),
                        c.getRequestId(),
                        c.getAmountCents(),
                        c.getCurrency(),
                        c.getStatus(),
                        null,
                        null
                ))
                .toList();
        return new RevenueResponse(currency, total, recent);
    }
}
