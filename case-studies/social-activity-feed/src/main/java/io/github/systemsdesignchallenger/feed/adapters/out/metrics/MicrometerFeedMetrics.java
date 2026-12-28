package io.github.systemsdesignchallenger.feed.adapters.out.metrics;

import io.github.systemsdesignchallenger.feed.application.FeedMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerFeedMetrics implements FeedMetrics {
  private final MeterRegistry registry;

  public MicrometerFeedMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("feed_operations", "action", action, "outcome", outcome).increment();
  }
}
