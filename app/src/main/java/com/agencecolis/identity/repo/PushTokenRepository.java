package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.PushToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushTokenRepository extends JpaRepository<PushToken, UUID> {

    Optional<PushToken> findByToken(String token);

    List<PushToken> findByUserId(UUID userId);

    void deleteByTokenIn(Collection<String> tokens);
}
