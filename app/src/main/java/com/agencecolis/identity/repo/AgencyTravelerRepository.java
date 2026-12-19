package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.AgencyTraveler;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgencyTravelerRepository extends JpaRepository<AgencyTraveler, UUID> {

    List<AgencyTraveler> findByAgencyIdOrderByCreatedAtDesc(UUID agencyId);

    boolean existsByLoginIgnoreCase(String login);

    Optional<AgencyTraveler> findByLoginIgnoreCase(String login);
}
