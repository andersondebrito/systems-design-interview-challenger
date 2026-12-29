package io.github.systemsdesignchallenger.video.application;

import java.time.Instant;

public record SignedUrl(String url, Instant expiresAt) {}
