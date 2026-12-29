package io.github.systemsdesignchallenger.dispatch.domain;

import java.time.Duration;
import java.time.Instant;

public final class LocationFreshness {
  private LocationFreshness() {}

  public static boolean accept(long incomingSequence, Instant incomingRecordedAt, Long storedSequence, Instant storedRecordedAt) {
    if (incomingRecordedAt == null) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "recordedAt is required");
    }
    if (storedSequence == null) {
      return true;
    }
    if (incomingSequence < storedSequence) {
      return false;
    }
    if (incomingSequence == storedSequence) {
      return false;
    }
    return storedRecordedAt == null || !incomingRecordedAt.isBefore(storedRecordedAt);
  }

  public static boolean fresh(Instant recordedAt, Instant now, Duration ttl) {
    if (recordedAt == null || now == null || ttl == null || ttl.isZero() || ttl.isNegative()) {
      return false;
    }
    return !recordedAt.plus(ttl).isBefore(now) && !recordedAt.isAfter(now.plusSeconds(5));
  }
}
