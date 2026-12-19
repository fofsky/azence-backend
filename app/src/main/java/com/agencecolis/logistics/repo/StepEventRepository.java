package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.StepEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface StepEventRepository extends JpaRepository<StepEvent, UUID> {

    List<StepEvent> findByShipmentIdOrderByConfirmedAtAsc(UUID shipmentId);

    List<StepEvent> findByShipmentIdIn(Collection<UUID> shipmentIds);
}
