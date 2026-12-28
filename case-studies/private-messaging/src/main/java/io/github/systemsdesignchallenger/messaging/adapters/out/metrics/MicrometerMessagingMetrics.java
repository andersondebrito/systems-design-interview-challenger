package io.github.systemsdesignchallenger.messaging.adapters.out.metrics;

import io.github.systemsdesignchallenger.messaging.application.MessagingMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerMessagingMetrics implements MessagingMetrics {
  private final MeterRegistry registry;

  public MicrometerMessagingMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("messaging_operations", "action", action, "outcome", outcome).increment();
  }
}
