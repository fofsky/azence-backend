package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.RequestContest;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequestContestRepository extends JpaRepository<RequestContest, UUID> {

    Optional<RequestContest> findByRequestId(UUID requestId);

    List<RequestContest> findByRequestIdIn(Collection<UUID> requestIds);
}