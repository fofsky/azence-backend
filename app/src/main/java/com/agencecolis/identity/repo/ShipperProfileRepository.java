package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.ShipperProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ShipperProfileRepository extends JpaRepository<ShipperProfile, UUID> {
}
