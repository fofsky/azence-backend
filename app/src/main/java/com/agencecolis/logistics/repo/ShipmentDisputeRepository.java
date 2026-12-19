package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.ShipmentDispute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentDisputeRepository extends JpaRepository<ShipmentDispute, UUID> {

    Optional<ShipmentDispute> findByShipmentId(UUID shipmentId);

    List<ShipmentDispute> findByProviderIdOrderByCreatedAtDesc(UUID providerId);

    List<ShipmentDispute> findByStatus(String status);

    List<ShipmentDispute> findByProviderIdAndId(UUID providerId, UUID id);

    @Query(
            value = """
                    SELECT sd.* FROM logistics.shipment_disputes sd
                    INNER JOIN logistics.shipments s ON s.id = sd.shipment_id
                    WHERE sd.provider_id = :providerId
                    AND (
                        (
                            LENGTH(:hexNeedle) >= :minHex
                            AND (
                                RIGHT(REPLACE(sd.id::text, '-', ''), 6) ILIKE CONCAT('%%', :hexNeedle, '%%')
                                OR (
                                    LENGTH(:hexNeedle) >= :minUuid
                                    AND REPLACE(sd.id::text, '-', '') ILIKE CONCAT('%%', :hexNeedle, '%%')
                                )
                            )
                        )
                        OR (
                            LENGTH(:trackingNeedle) >= :minTracking
                            AND LOWER(REPLACE(REPLACE(s.tracking_code, '-', ''), ' ', ''))
                                LIKE CONCAT('%%', :trackingNeedle, '%%')
                        )
                    )
                    ORDER BY sd.created_at DESC
                    """,
            nativeQuery = true
    )
    List<ShipmentDispute> findByProviderAndReferenceFragment(
            @Param("providerId") UUID providerId,
            @Param("hexNeedle") String hexNeedle,
            @Param("trackingNeedle") String trackingNeedle,
            @Param("minHex") int minHex,
            @Param("minUuid") int minUuid,
            @Param("minTracking") int minTracking
    );
}