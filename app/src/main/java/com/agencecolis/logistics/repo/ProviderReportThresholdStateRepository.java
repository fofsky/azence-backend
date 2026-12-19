package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.ProviderReportThresholdState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProviderReportThresholdStateRepository extends JpaRepository<ProviderReportThresholdState, UUID> {
}