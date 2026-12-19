package com.agencecolis.messaging.repo;

import com.agencecolis.messaging.domain.MessageThread;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MessageThreadRepository extends JpaRepository<MessageThread, UUID> {

    Optional<MessageThread> findBySubjectTypeAndSubjectId(String subjectType, UUID subjectId);
}
