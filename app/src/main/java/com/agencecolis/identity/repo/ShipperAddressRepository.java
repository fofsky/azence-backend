package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.ShipperAddress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ShipperAddressRepository extends JpaRepository<ShipperAddress, UUID> {
}
