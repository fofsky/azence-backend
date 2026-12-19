package com.agencecolis.admin.repo;

import com.agencecolis.admin.domain.DisputeNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DisputeNoteRepository extends JpaRepository<DisputeNote, UUID> {

    List<DisputeNote> findByDisputeIdOrderByCreatedAtAsc(UUID disputeId);
}