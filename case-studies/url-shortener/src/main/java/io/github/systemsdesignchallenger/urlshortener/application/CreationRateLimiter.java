package io.github.systemsdesignchallenger.urlshortener.application;

import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import java.time.Duration;
import java.time.Instant;

public interface CreationRateLimiter {
  Decision tryAcquire(OwnerId owner, Instant now);

  record Decision(boolean allowed, Duration retryAfter) {}
}
