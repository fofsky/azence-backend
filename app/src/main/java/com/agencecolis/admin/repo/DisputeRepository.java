package com.agencecolis.admin.repo;

import com.agencecolis.admin.domain.Dispute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DisputeRepository extends JpaRepository<Dispute, UUID> {

    List<Dispute> findAllByOrderByOpenedAtDesc();

    Optional<Dispute> findByShipmentDisputeId(UUID shipmentDisputeId);

    Optional<Dispute> findByContestedRequestId(UUID contestedRequestId);

    Optional<Dispute> findByReportedMessageId(UUID reportedMessageId);

    @Query(
            value = """
                    SELECT d.* FROM admin.disputes d
                    WHERE (
                        LENGTH(:hexNeedle) >= :minHex
                        AND (
                            RIGHT(REPLACE(d.id::text, '-', ''), 6) ILIKE CONCAT('%%', :hexNeedle, '%%')
                            OR (
                                LENGTH(:hexNeedle) >= :minUuid
                                AND REPLACE(d.id::text, '-', '') ILIKE CONCAT('%%', :hexNeedle, '%%')
                            )
                        )
                    )
                    OR (
                        LENGTH(:trackingNeedle) >= :minTracking
                        AND LOWER(REPLACE(REPLACE(d.target_path, '-', ''), ' ', ''))
                            LIKE CONCAT('%%', :trackingNeedle, '%%')
                    )
                    ORDER BY d.opened_at DESC
                    """,
            nativeQuery = true
    )
    List<Dispute> findByReferenceFragmentOrderByOpenedAtDesc(
            @Param("hexNeedle") String hexNeedle,
            @Param("trackingNeedle") String trackingNeedle,
            @Param("minHex") int minHex,
            @Param("minUuid") int minUuid,
            @Param("minTracking") int minTracking
    );
}