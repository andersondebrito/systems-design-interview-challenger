package io.github.systemsdesignchallenger.video.application;

import java.time.Instant;
import java.util.UUID;

public record OutboxEvent(
    UUID eventId, UUID assetId, String eventType, int eventVersion, String payloadJson, Instant createdAt) {}
