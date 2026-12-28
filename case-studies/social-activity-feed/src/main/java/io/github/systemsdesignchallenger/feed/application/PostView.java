package io.github.systemsdesignchallenger.feed.application;

import java.time.Instant;
import java.util.UUID;

public record PostView(
    UUID id,
    String authorId,
    String text,
    String visibility,
    String fanoutMode,
    Instant createdAt) {}
