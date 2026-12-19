package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.ParcelRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ParcelRequestRepository extends JpaRepository<ParcelRequest, UUID> {

    boolean existsByTripId(UUID tripId);

    List<ParcelRequest> findByTripIdIn(Collection<UUID> tripIds);

    List<ParcelRequest> findByShipperId(UUID shipperId);

    List<ParcelRequest> findByShipperIdIn(Collection<UUID> shipperIds);

    @Query("""
            select count(r) from ParcelRequest r, Trip t
            where r.tripId = t.id and t.providerId = :providerId
            and r.createdAt >= :from and r.createdAt < :to
            """)
    long countForProviderBetween(
            @Param("providerId") UUID providerId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            select count(r) from ParcelRequest r, Trip t
            where r.tripId = t.id and t.providerId = :providerId and r.shipperId = :shipperId
            """)
    long countForProviderAndShipper(
            @Param("providerId") UUID providerId,
            @Param("shipperId") UUID shipperId
    );

    long countByStatusIgnoreCase(String status);

    long countByStatusIgnoreCaseAndCreatedAtBefore(String status, Instant before);
}
