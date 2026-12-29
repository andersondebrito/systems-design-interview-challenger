package io.github.systemsdesignchallenger.dispatch.adapters.out.metrics;

import io.github.systemsdesignchallenger.dispatch.application.DispatchMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerDispatchMetrics implements DispatchMetrics {
  private final MeterRegistry registry;

  public MicrometerDispatchMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("dispatch_operations", "action", action, "outcome", outcome).increment();
  }
}
