package com.agencecolis.media;

import java.util.Optional;
import java.util.UUID;

public interface StoredFiles {

    Optional<String> completedUrl(UUID fileId, UUID ownerId);
}
