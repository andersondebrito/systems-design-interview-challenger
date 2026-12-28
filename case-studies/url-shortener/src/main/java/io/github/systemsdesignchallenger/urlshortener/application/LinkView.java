package io.github.systemsdesignchallenger.urlshortener.application;

import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import java.time.Instant;

public record LinkView(
    String code,
    String destination,
    LinkStatus status,
    long version,
    Instant createdAt,
    Instant expiresAt,
    String link) {}
