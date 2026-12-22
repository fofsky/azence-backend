package com.agencecolis.payments.service;

import com.stripe.model.PaymentIntent;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StripeCustomerReceiptPolicyTest {

    @Test
    void parcelMetadataIsExcluded() {
        PaymentIntent intent = new PaymentIntent();
        intent.setAmount(1000L);
        intent.setMetadata(Map.of(
                "chargeId", UUID.randomUUID().toString(),
                "requestId", UUID.randomUUID().toString()
        ));
        assertThat(StripeCustomerReceiptPolicy.shouldSendCustomerReceipt(intent, true)).isFalse();
    }

    @Test
    void providerPaymentWithoutParcelMetadataIsIncluded() {
        PaymentIntent intent = new PaymentIntent();
        intent.setAmount(2900L);
        intent.setMetadata(Map.of("providerId", UUID.randomUUID().toString()));
        assertThat(StripeCustomerReceiptPolicy.shouldSendCustomerReceipt(intent, true)).isTrue();
    }
}