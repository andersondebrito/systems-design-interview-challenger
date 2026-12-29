package io.github.systemsdesignchallenger.mcp.adapters.out.metrics;

import io.github.systemsdesignchallenger.mcp.application.McpMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerMcpMetrics implements McpMetrics {
  private final MeterRegistry registry;

  public MicrometerMcpMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("mcp_operations", "action", action, "outcome", outcome).increment();
  }
}
