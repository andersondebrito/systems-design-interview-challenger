package io.github.systemsdesignchallenger.vectors.adapters.out.metrics;

import io.github.systemsdesignchallenger.vectors.application.VectorMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerVectorMetrics implements VectorMetrics {
  private final MeterRegistry registry;

  public MicrometerVectorMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("vector_operations", "action", action, "outcome", outcome).increment();
  }
}
