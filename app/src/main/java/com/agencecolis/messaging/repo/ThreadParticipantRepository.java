package com.agencecolis.messaging.repo;

import com.agencecolis.messaging.domain.ThreadParticipant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ThreadParticipantRepository extends JpaRepository<ThreadParticipant, ThreadParticipant.Pk> {

    boolean existsByThreadIdAndUserId(UUID threadId, UUID userId);

    List<ThreadParticipant> findByUserId(UUID userId);

    List<ThreadParticipant> findByThreadId(UUID threadId);
}
