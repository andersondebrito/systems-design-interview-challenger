package io.github.systemsdesignchallenger.video.application;

import java.time.Instant;
import java.util.UUID;

public record PlaybackView(UUID assetId, String playbackUrl, Instant expiresAt, String freshness) {}
