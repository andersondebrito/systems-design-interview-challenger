package io.github.systemsdesignchallenger.video.application;

import java.time.Instant;
import java.util.UUID;

public record UploadSession(
    UUID id,
    String status,
    String objectKey,
    String uploadUrl,
    Instant uploadUrlExpiresAt,
    Instant sessionExpiresAt) {}
