package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.OtpChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {
    Optional<OtpChallenge> findByCodeHashAndConsumedAtIsNull(String codeHash);

    Optional<OtpChallenge> findByUserIdAndCodeHashAndConsumedAtIsNull(UUID userId, String codeHash);

    List<OtpChallenge> findByConsumedAtIsNull();
}
