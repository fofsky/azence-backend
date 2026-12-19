package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByRequestId(UUID requestId);

    List<Shipment> findByRequestIdIn(Collection<UUID> requestIds);

    boolean existsByTrackingCode(String trackingCode);

    Optional<Shipment> findByTrackingCodeIgnoreCase(String trackingCode);

    List<Shipment> findByTrackingCodeStartingWithIgnoreCase(String trackingCode);

    List<Shipment> findByRequestIdInAndPaidTrue(Collection<UUID> requestIds);

    List<Shipment> findByTrackingCodeIgnoreCaseContaining(String fragment);

    @Query("""
            select count(s) from Shipment s, ParcelRequest r, Trip t
            where s.requestId = r.id and r.tripId = t.id
            and t.providerId = :providerId and s.paid = true
            and s.paidAt >= :from and s.paidAt < :to
            """)
    long countPaidForProviderBetween(
            @Param("providerId") UUID providerId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    long countByCurrentStepNot(String step);

    @Query("""
            select count(s) from Shipment s, ParcelRequest r
            where s.requestId = r.id and s.currentStep <> 'DELIVERED' and r.createdAt < :before
            """)
    long countActiveCreatedBefore(@Param("before") Instant before);
}
