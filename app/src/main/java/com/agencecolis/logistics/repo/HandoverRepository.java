package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.Handover;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HandoverRepository extends JpaRepository<Handover, UUID> {
}
