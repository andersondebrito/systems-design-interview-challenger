package io.github.systemsdesignchallenger.video.application;

import java.util.UUID;

public record IdempotencyHit(String requestHash, UUID assetId) {}
