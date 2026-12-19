package com.agencecolis.media.web;

import com.agencecolis.media.service.MediaService;
import com.agencecolis.media.web.dto.FileUrlResponse;
import com.agencecolis.media.web.dto.SignUploadResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class MediaController {

    private final MediaService mediaService;

    @PostMapping("/api/uploads")
    SignUploadResponse signUpload(@Valid @RequestBody SignUploadRequest request) {
        return mediaService.signUpload(
                SecuritySupport.requireUser(),
                request.purpose(),
                request.contentType(),
                request.sizeBytes()
        );
    }

    @PostMapping("/api/uploads/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@PathVariable UUID id) {
        mediaService.complete(SecuritySupport.requireUser(), id);
    }

    @GetMapping("/api/files/{id}/url")
    FileUrlResponse signedGet(@PathVariable UUID id) {
        return mediaService.signedGet(SecuritySupport.requireUser(), id);
    }

    public record SignUploadRequest(
            @NotBlank String purpose,
            @NotBlank String contentType,
            @Positive long sizeBytes
    ) {
    }
}
