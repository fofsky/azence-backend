package com.agencecolis.media.service;

import com.agencecolis.media.config.S3Properties;
import com.agencecolis.media.domain.StoredObject;
import com.agencecolis.media.repo.StoredObjectRepository;
import com.agencecolis.media.web.dto.FileUrlResponse;
import com.agencecolis.media.web.dto.PublicCoverPayload;
import com.agencecolis.media.web.dto.SignUploadResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MediaService {

    private static final Duration PRESIGN_TTL = Duration.ofMinutes(15);
    private static final long MAX_SIZE_BYTES = 25L * 1024 * 1024;

    private final StoredObjectRepository storedObjectRepository;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Properties s3Properties;

    @Transactional
    public SignUploadResponse signUpload(JwtPrincipal principal, String purpose, String contentType, long sizeBytes) {
        if (sizeBytes > MAX_SIZE_BYTES) {
            throw new BadRequestException("File exceeds maximum size of 25MB.");
        }
        String normalizedPurpose = purpose.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        UUID id = UUID.randomUUID();
        String objectKey = principal.id() + "/" + normalizedPurpose + "/" + id;
        StoredObject stored = storedObjectRepository.save(new StoredObject(
                id,
                principal.id(),
                normalizedPurpose,
                objectKey,
                contentType,
                sizeBytes
        ));

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(s3Properties.bucket())
                .key(objectKey)
                .contentType(contentType)
                .contentLength(sizeBytes)
                .build();
        String uploadUrl = s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                        .signatureDuration(PRESIGN_TTL)
                        .putObjectRequest(putObjectRequest)
                        .build())
                .url()
                .toString();

        return new SignUploadResponse(
                stored.getId(),
                stored.getObjectKey(),
                uploadUrl,
                stored.getContentType(),
                stored.getSizeBytes()
        );
    }

    @Transactional
    public void complete(JwtPrincipal principal, UUID id) {
        StoredObject stored = storedObjectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Upload not found."));
        if (!stored.getOwnerId().equals(principal.id())) {
            throw new ForbiddenException("You do not own this upload.");
        }
        if (!stored.isCompleted()) {
            stored.markCompleted();
        }
    }

    @Transactional(readOnly = true)
    public FileUrlResponse signedGet(JwtPrincipal principal, UUID id) {
        StoredObject stored = storedObjectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("File not found."));
        if (!stored.getOwnerId().equals(principal.id())) {
            throw new ForbiddenException("You do not own this file.");
        }
        if (!stored.isCompleted()) {
            throw new BadRequestException("Upload is not completed.");
        }
        String url = presignGetUrl(stored);
        return new FileUrlResponse(stored.getId(), stored.getObjectKey(), url);
    }

    @Transactional(readOnly = true)
    public Optional<String> completedFileUrl(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return storedObjectRepository.findById(id)
                .filter(StoredObject::isCompleted)
                .map(this::presignGetUrl);
    }

    @Transactional(readOnly = true)
    public Optional<String> providerCoverUrl(UUID providerUserId, String coverKey) {
        return resolveProviderCover(providerUserId, coverKey).map(this::presignGetUrl);
    }

    @Transactional(readOnly = true)
    public Optional<PublicCoverPayload> readProviderCover(UUID providerUserId, String coverKey) {
        return resolveProviderCover(providerUserId, coverKey).map(stored -> {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(s3Properties.bucket())
                    .key(stored.getObjectKey())
                    .build();
            ResponseBytes<GetObjectResponse> object = s3Client.getObjectAsBytes(request);
            return new PublicCoverPayload(object.asByteArray(), stored.getContentType());
        });
    }

    private Optional<StoredObject> resolveProviderCover(UUID providerUserId, String coverKey) {
        if (coverKey == null || coverKey.isBlank() || providerUserId == null) {
            return Optional.empty();
        }
        UUID fileId;
        try {
            fileId = UUID.fromString(coverKey.trim());
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        return storedObjectRepository.findById(fileId)
                .filter(StoredObject::isCompleted)
                .filter(stored -> stored.getOwnerId().equals(providerUserId));
    }

    public Optional<String> completedUrl(UUID fileId, UUID ownerId) {
        if (fileId == null || ownerId == null) {
            return Optional.empty();
        }
        return storedObjectRepository.findById(fileId)
                .filter(StoredObject::isCompleted)
                .filter(stored -> stored.getOwnerId().equals(ownerId))
                .map(this::presignGetUrl);
    }

    private String presignGetUrl(StoredObject stored) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(s3Properties.bucket())
                .key(stored.getObjectKey())
                .build();
        return s3Presigner.presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(PRESIGN_TTL)
                        .getObjectRequest(getObjectRequest)
                        .build())
                .url()
                .toString();
    }
}
