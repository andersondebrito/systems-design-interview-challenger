package io.github.systemsdesignchallenger.search.adapters.out.metrics;

import io.github.systemsdesignchallenger.search.application.SearchMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerSearchMetrics implements SearchMetrics {
  private final MeterRegistry registry;

  public MicrometerSearchMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("search_operations", "action", action, "outcome", outcome).increment();
  }
}
