package com.agencecolis.logistics;

import java.util.Optional;
import java.util.UUID;

/**
 * What the payments module may charge for a request.
 * Empty until the provider has confirmed the weight in person.
 */
public interface RequestPaymentGate {

    Optional<ConfirmedRequestPayment> findPayable(UUID requestId);

    record ConfirmedRequestPayment(UUID providerId, long amountCents) {
    }
}
