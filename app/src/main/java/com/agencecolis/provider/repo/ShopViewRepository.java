package com.agencecolis.provider.repo;

import com.agencecolis.provider.domain.ShopView;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface ShopViewRepository extends JpaRepository<ShopView, UUID> {

    long countByProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(
            UUID profileId,
            Instant fromInclusive,
            Instant toExclusive
    );
}
