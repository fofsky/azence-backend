package com.agencecolis.admin.repo;

import com.agencecolis.admin.domain.PlatformSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PlatformSettingsRepository extends JpaRepository<PlatformSettings, UUID> {
}