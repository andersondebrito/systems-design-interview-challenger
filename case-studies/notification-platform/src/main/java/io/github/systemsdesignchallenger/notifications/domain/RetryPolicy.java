package io.github.systemsdesignchallenger.notifications.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record RetryPolicy(int maxAttempts, Duration baseDelay, int jitterBoundMs) {
  public RetryPolicy {
    if (maxAttempts < 1 || maxAttempts > 10 || baseDelay == null || baseDelay.isZero() || baseDelay.isNegative()
        || jitterBoundMs < 0 || jitterBoundMs > 10_000) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Retry policy is invalid");
    }
  }

  public boolean exhausted(int attemptCount) {
    return attemptCount >= maxAttempts;
  }

  public Instant nextRetryAt(Instant now, int attemptCount, UUID notificationId) {
    long multiplier = 1L << Math.max(0, attemptCount - 1);
    long jitter = jitterBoundMs == 0 ? 0 : Math.floorMod(notificationId.hashCode(), jitterBoundMs);
    return now.plus(baseDelay.multipliedBy(multiplier)).plusMillis(jitter);
  }
}
