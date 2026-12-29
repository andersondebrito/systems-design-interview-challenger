package io.github.systemsdesignchallenger.analytics.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public final class WindowRules {
  public static final Duration DEFAULT_WIDTH = Duration.ofMinutes(1);
  public static final Duration DEFAULT_LATENESS = Duration.ofMinutes(2);

  private WindowRules() {}

  public static Instant windowStart(Instant occurredAt, Duration width) {
    EventTime.requireUtc(occurredAt);
    requirePositive(width, "Window width");
    long widthMs = width.toMillis();
    if (widthMs <= 0) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Window width must be at least 1 ms");
    }
    long startMs = Math.floorDiv(occurredAt.toEpochMilli(), widthMs) * widthMs;
    return Instant.ofEpochMilli(startMs);
  }

  public static Instant windowEnd(Instant occurredAt, Duration width) {
    return windowStart(occurredAt, width).plus(width);
  }

  public static boolean isLate(Instant watermark, Instant windowEnd, Duration allowedLateness) {
    Objects.requireNonNull(windowEnd, "windowEnd");
    requireNonNegative(allowedLateness, "Allowed lateness");
    if (watermark == null) {
      return false;
    }
    Instant closeAt = windowEnd.plus(allowedLateness);
    return !watermark.isBefore(closeAt);
  }

  public static Instant advance(Instant watermark, Instant occurredAt) {
    EventTime.requireUtc(occurredAt);
    if (watermark == null || occurredAt.isAfter(watermark)) {
      return occurredAt;
    }
    return watermark;
  }

  public static void requireBucket(String bucket) {
    if (!"1m".equals(bucket)) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Only bucket 1m is supported");
    }
  }

  private static void requirePositive(Duration duration, String name) {
    if (duration == null || duration.isZero() || duration.isNegative()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, name + " must be positive");
    }
  }

  private static void requireNonNegative(Duration duration, String name) {
    if (duration == null || duration.isNegative()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, name + " must be non-negative");
    }
  }
}
