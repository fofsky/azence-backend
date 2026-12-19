package com.agencecolis.provider.repo;

import com.agencecolis.provider.domain.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    List<Document> findByCaseId(UUID caseId);
}
