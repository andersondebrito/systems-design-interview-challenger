package io.github.systemsdesignchallenger.analytics.domain;

import java.time.Duration;
import java.time.Instant;

public final class EventTime {
  private EventTime() {}

  public static Instant requireUtc(Instant occurredAt) {
    if (occurredAt == null) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "occurredAt is required");
    }
    return occurredAt;
  }

  public static void rejectSkew(Instant occurredAt, Instant now, Duration futureSkew, Duration retention) {
    requireUtc(occurredAt);
    if (now == null || futureSkew == null || retention == null) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Clock bounds are required");
    }
    if (occurredAt.isAfter(now.plus(futureSkew))) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "occurredAt is too far in the future");
    }
    if (occurredAt.isBefore(now.minus(retention))) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "occurredAt is older than retention");
    }
  }
}
