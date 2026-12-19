package com.agencecolis.logistics;

import java.time.Instant;
import java.util.UUID;

/**
 * Request and paid-parcel counts the provider module may show for an agency.
 */
public interface AgencyActivity {

    Counts counts(UUID providerUserId, Instant fromInclusive, Instant toExclusive);

    boolean hasRequest(UUID providerUserId, UUID shipperId);

    record Counts(long requests, long paidShipments) {
    }
}
