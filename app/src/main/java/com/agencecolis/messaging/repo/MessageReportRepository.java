package com.agencecolis.messaging.repo;

import com.agencecolis.messaging.domain.MessageReport;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MessageReportRepository extends JpaRepository<MessageReport, UUID> {

    boolean existsByMessageIdAndReporterUserId(UUID messageId, UUID reporterUserId);

    Optional<MessageReport> findByMessageIdAndReporterUserId(UUID messageId, UUID reporterUserId);
}