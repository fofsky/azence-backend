package com.agencecolis.admin.access;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdminPermissionRepository extends JpaRepository<AdminPermissionGrant, AdminPermissionGrant.Key> {

    List<AdminPermissionGrant> findByKey_UserId(UUID userId);

    void deleteByKey_UserId(UUID userId);
}
