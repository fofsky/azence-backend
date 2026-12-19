package com.agencecolis.logistics.service;

import com.agencecolis.logistics.AgencyActivity;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgencyActivityService implements AgencyActivity {

    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;

    @Override
    @Transactional(readOnly = true)
    public Counts counts(UUID providerUserId, Instant fromInclusive, Instant toExclusive) {
        long requests = parcelRequestRepository.countForProviderBetween(providerUserId, fromInclusive, toExclusive);
        long paidShipments = shipmentRepository.countPaidForProviderBetween(providerUserId, fromInclusive, toExclusive);
        return new Counts(requests, paidShipments);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasRequest(UUID providerUserId, UUID shipperId) {
        return parcelRequestRepository.countForProviderAndShipper(providerUserId, shipperId) > 0;
    }
}
