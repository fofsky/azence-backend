package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.AdminInvite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminInviteRepository extends JpaRepository<AdminInvite, UUID> {

    Optional<AdminInvite> findByTokenHashAndConsumedAtIsNull(String tokenHash);

    List<AdminInvite> findByUserIdAndConsumedAtIsNull(UUID userId);
}
