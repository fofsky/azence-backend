package com.agencecolis.identity.repo;

import com.agencecolis.identity.domain.User;
import com.agencecolis.platform.identity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRole(Role role);

    long countByAuthStatusIgnoreCase(String authStatus);

    long countByAuthStatusIgnoreCaseAndCreatedAtBefore(String authStatus, java.time.Instant before);
}
