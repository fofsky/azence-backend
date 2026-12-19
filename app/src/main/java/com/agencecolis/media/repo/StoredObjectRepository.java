package com.agencecolis.media.repo;

import com.agencecolis.media.domain.StoredObject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StoredObjectRepository extends JpaRepository<StoredObject, UUID> {
}
