package io.github.systemsdesignchallenger.analytics.domain;

import java.time.Duration;
import java.time.Instant;

public record QueryWindow(Instant from, Instant to) {
  public QueryWindow {
    if (from == null || to == null) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "from and to are required");
    }
    if (!to.isAfter(from)) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "to must be after from");
    }
  }

  public static QueryWindow parse(Instant from, Instant to, Duration maxWindow) {
    QueryWindow window = new QueryWindow(from, to);
    if (maxWindow == null || maxWindow.isZero() || maxWindow.isNegative()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Query window bound is required");
    }
    if (Duration.between(from, to).compareTo(maxWindow) > 0) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Query window exceeds the configured bound");
    }
    return window;
  }
}
