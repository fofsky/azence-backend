package com.agencecolis.media;

import com.agencecolis.media.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class StoredFileAccess implements StoredFiles {

    private final MediaService media;

    @Override
    public Optional<String> completedUrl(UUID fileId, UUID ownerId) {
        return media.completedUrl(fileId, ownerId);
    }
}
