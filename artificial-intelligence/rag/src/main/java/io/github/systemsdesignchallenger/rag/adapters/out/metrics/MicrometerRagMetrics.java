package io.github.systemsdesignchallenger.rag.adapters.out.metrics;

import io.github.systemsdesignchallenger.rag.application.RagMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerRagMetrics implements RagMetrics {
  private final MeterRegistry registry;

  public MicrometerRagMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("rag_operations", "action", action, "outcome", outcome).increment();
  }
}
