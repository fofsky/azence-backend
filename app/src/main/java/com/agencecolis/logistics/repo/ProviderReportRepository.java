package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.ProviderReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProviderReportRepository extends JpaRepository<ProviderReport, UUID> {

    boolean existsByProviderProfileIdAndReporterUserIdAndCreatedAtGreaterThanEqual(
            UUID providerProfileId,
            UUID reporterUserId,
            Instant since
    );

    Optional<ProviderReport> findFirstByProviderProfileIdAndReporterUserIdOrderByCreatedAtDesc(
            UUID providerProfileId,
            UUID reporterUserId
    );

    @Query("""
            select count(distinct r.reporterUserId)
            from ProviderReport r
            where r.providerProfileId = :profileId
              and r.createdAt >= :since
            """)
    long countDistinctReportersSince(@Param("profileId") UUID profileId, @Param("since") Instant since);

    long countByProviderProfileId(UUID providerProfileId);

    Optional<ProviderReport> findFirstByProviderProfileIdOrderByCreatedAtDesc(UUID providerProfileId);

    Page<ProviderReport> findByProviderProfileIdOrderByCreatedAtDesc(UUID providerProfileId, Pageable pageable);

    Page<ProviderReport> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("""
            select r.providerProfileId, count(distinct r.reporterUserId)
            from ProviderReport r
            where r.createdAt >= :since
            group by r.providerProfileId
            """)
    List<Object[]> countDistinctReportersByProfileSince(@Param("since") Instant since);

    List<ProviderReport> findTop5ByProviderProfileIdOrderByCreatedAtDesc(UUID providerProfileId);
}