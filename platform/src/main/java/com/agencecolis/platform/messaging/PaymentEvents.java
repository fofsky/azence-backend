package com.agencecolis.platform.messaging;

import java.util.UUID;

public final class PaymentEvents {

    public static final String EXCHANGE = "agence.events";
    public static final String CHARGE_SUCCEEDED = "payment.charge.succeeded";
    public static final String SUBSCRIPTION_UPDATED = "payment.subscription.updated";

    private PaymentEvents() {
    }

    public record ChargeSucceeded(
            UUID chargeId,
            UUID requestId,
            UUID providerId,
            long amountCents,
            String currency,
            String stripePaymentIntentId
    ) {
    }

    public record SubscriptionUpdated(
            UUID subscriptionId,
            UUID providerId,
            String plan,
            String status
    ) {
    }
}
