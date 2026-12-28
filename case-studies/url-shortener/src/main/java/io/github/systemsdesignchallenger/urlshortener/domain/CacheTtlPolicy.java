package io.github.systemsdesignchallenger.urlshortener.domain;

import java.time.Duration;
import java.time.Instant;

public final class CacheTtlPolicy {
  private CacheTtlPolicy() {}

  public static Duration positiveTtl(Instant expiresAt, Instant now, Duration maxTtl) {
    if (maxTtl == null || maxTtl.isNegative() || maxTtl.isZero()) {
      throw new IllegalArgumentException("maxTtl must be positive");
    }
    if (expiresAt == null) {
      return maxTtl;
    }
    Duration remaining = Duration.between(now, expiresAt);
    if (remaining.isZero() || remaining.isNegative()) {
      return Duration.ZERO;
    }
    return remaining.compareTo(maxTtl) < 0 ? remaining : maxTtl;
  }
}
