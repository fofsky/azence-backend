package com.agencecolis.provider.repo;

import com.agencecolis.provider.domain.AgencyReview;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgencyReviewRepository extends JpaRepository<AgencyReview, UUID> {

    List<AgencyReview> findByProfileId(UUID profileId);

    List<AgencyReview> findByProfileIdOrderByCreatedAtDesc(UUID profileId, Pageable pageable);

    Optional<AgencyReview> findByProfileIdAndAuthorUserId(UUID profileId, UUID authorUserId);

    long countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            UUID profileId,
            Instant fromInclusive,
            Instant toExclusive
    );

    List<AgencyReview> findByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            UUID profileId,
            Instant fromInclusive,
            Instant toExclusive
    );
}
