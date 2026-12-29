package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import java.time.Instant;
import java.util.UUID;

public record AssetView(
    UUID id,
    String title,
    String contentType,
    int declaredSizeBytes,
    AssetStatus status,
    long version,
    String transcoder,
    Instant uploadExpiresAt,
    Instant createdAt,
    Instant updatedAt) {}
