package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.AdminTrustedDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdminTrustedDeviceRepository extends JpaRepository<AdminTrustedDevice, AdminTrustedDevice.Key> {

    void deleteByKey_UserId(UUID userId);
}
