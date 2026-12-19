package com.agencecolis.provider.repo;

import com.agencecolis.provider.domain.VerificationCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VerificationCaseRepository extends JpaRepository<VerificationCase, UUID> {

    Optional<VerificationCase> findFirstByProfileIdAndStatusOrderByIdDesc(UUID profileId, String status);

    List<VerificationCase> findByProfileId(UUID profileId);

    long countByStatusIgnoreCase(String status);
}
