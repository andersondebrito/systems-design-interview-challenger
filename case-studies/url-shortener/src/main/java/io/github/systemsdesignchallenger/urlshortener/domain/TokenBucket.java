package io.github.systemsdesignchallenger.urlshortener.domain;

import java.time.Duration;
import java.time.Instant;

public final class TokenBucket {
  private final int capacity;
  private final double refillPerSecond;
  private double tokens;
  private Instant updated;

  public TokenBucket(int capacity, double refillPerSecond, Instant now) {
    if (capacity < 1 || refillPerSecond <= 0 || now == null) {
      throw new IllegalArgumentException("Token bucket bounds are invalid");
    }
    this.capacity = capacity;
    this.refillPerSecond = refillPerSecond;
    this.tokens = capacity;
    this.updated = now;
  }

  public synchronized boolean tryAcquire(Instant now) {
    refill(now);
    if (tokens < 1.0d) {
      return false;
    }
    tokens -= 1.0d;
    return true;
  }

  public synchronized Duration retryAfter(Instant now) {
    refill(now);
    if (tokens >= 1.0d) {
      return Duration.ZERO;
    }
    double missing = 1.0d - tokens;
    long millis = (long) Math.ceil(missing / refillPerSecond * 1000.0d);
    return Duration.ofMillis(Math.max(millis, 1L));
  }

  private void refill(Instant now) {
    Instant effective = now.isBefore(updated) ? updated : now;
    double elapsedSeconds = Duration.between(updated, effective).toNanos() / 1_000_000_000.0d;
    tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
    updated = effective;
  }
}
