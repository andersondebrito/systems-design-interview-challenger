package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Instant;

public record FencingToken(long generation, String workerId, Instant leaseExpiresAt) {
  public FencingToken {
    if (generation < 1 || workerId == null || workerId.isBlank() || leaseExpiresAt == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Fencing token is invalid");
    }
  }

  public boolean expired(Instant now) {
    return !now.isBefore(leaseExpiresAt);
  }
}
