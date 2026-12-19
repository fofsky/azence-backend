package com.agencecolis.payments.service;

import com.agencecolis.payments.repo.ChargeRepository;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.param.PaymentIntentRetrieveParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StripePaymentCardService {

    private final StripeClient stripeClient;
    private final ChargeRepository chargeRepository;

    public record Card(String brand, String last4) {
    }

    public Optional<Card> forParcelRequest(UUID requestId) {
        if (requestId == null) {
            return Optional.empty();
        }
        return chargeRepository.findByRequestId(requestId)
                .map(com.agencecolis.payments.domain.Charge::getStripePaymentIntentId)
                .flatMap(this::fromPaymentIntentId);
    }

    public Optional<Card> fromPaymentIntentId(String paymentIntentId) {
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return Optional.empty();
        }
        try {
            PaymentIntent intent = stripeClient.paymentIntents().retrieve(
                    paymentIntentId,
                    PaymentIntentRetrieveParams.builder().addExpand("payment_method").addExpand("latest_charge").build()
            );
            Optional<Card> fromMethod = cardFromPaymentMethod(intent.getPaymentMethodObject());
            if (fromMethod.isPresent()) {
                return fromMethod;
            }
            if (intent.getPaymentMethod() != null && !intent.getPaymentMethod().isBlank()) {
                PaymentMethod method = stripeClient.paymentMethods().retrieve(intent.getPaymentMethod());
                fromMethod = cardFromPaymentMethod(method);
                if (fromMethod.isPresent()) {
                    return fromMethod;
                }
            }
            if (intent.getLatestChargeObject() != null) {
                return cardFromStripeCharge(intent.getLatestChargeObject());
            }
            if (intent.getLatestCharge() != null && !intent.getLatestCharge().isBlank()) {
                com.stripe.model.Charge stripeCharge = stripeClient.charges().retrieve(intent.getLatestCharge());
                return cardFromStripeCharge(stripeCharge);
            }
        } catch (StripeException ignored) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    public Optional<Card> fromStripeChargeId(String chargeId) {
        if (chargeId == null || chargeId.isBlank()) {
            return Optional.empty();
        }
        try {
            return cardFromStripeCharge(stripeClient.charges().retrieve(chargeId));
        } catch (StripeException ignored) {
            return Optional.empty();
        }
    }

    private static Optional<Card> cardFromPaymentMethod(PaymentMethod method) {
        if (method == null || method.getCard() == null) {
            return Optional.empty();
        }
        String last4 = method.getCard().getLast4();
        if (last4 == null || last4.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new Card(normalizeBrand(method.getCard().getBrand()), last4));
    }

    private static Optional<Card> cardFromStripeCharge(com.stripe.model.Charge charge) {
        if (charge == null || charge.getPaymentMethodDetails() == null || charge.getPaymentMethodDetails().getCard() == null) {
            return Optional.empty();
        }
        var card = charge.getPaymentMethodDetails().getCard();
        String last4 = card.getLast4();
        if (last4 == null || last4.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new Card(normalizeBrand(card.getBrand()), last4));
    }

    static String normalizeBrand(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unknown";
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}