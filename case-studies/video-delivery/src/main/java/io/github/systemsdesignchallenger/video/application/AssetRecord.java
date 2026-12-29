package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.OwnerId;
import java.time.Instant;
import java.util.UUID;

public record AssetRecord(
    UUID id,
    OwnerId ownerId,
    String title,
    String contentType,
    int declaredSizeBytes,
    ObjectKey objectKey,
    ObjectKey manifestKey,
    AssetStatus status,
    long version,
    int attemptCount,
    String lastError,
    Instant uploadExpiresAt,
    Instant createdAt,
    Instant updatedAt) {}
