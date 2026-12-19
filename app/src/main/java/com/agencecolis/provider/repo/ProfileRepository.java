package com.agencecolis.provider.repo;

import com.agencecolis.provider.domain.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileRepository extends JpaRepository<Profile, UUID> {

    Optional<Profile> findByUserId(UUID userId);

    List<Profile> findByUserIdIn(Collection<UUID> userIds);

    boolean existsByUserId(UUID userId);

    long countByVerificationStatusIgnoreCase(String verificationStatus);

    @Query("select p.userId from Profile p where p.suspended = true")
    List<UUID> findSuspendedUserIds();
}
