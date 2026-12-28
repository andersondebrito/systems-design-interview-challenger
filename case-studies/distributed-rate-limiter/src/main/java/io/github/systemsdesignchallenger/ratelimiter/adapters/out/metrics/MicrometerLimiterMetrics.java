package io.github.systemsdesignchallenger.ratelimiter.adapters.out.metrics;

import io.github.systemsdesignchallenger.ratelimiter.application.LimiterMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerLimiterMetrics implements LimiterMetrics {
  private final MeterRegistry registry;

  public MicrometerLimiterMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String policy, String decision) {
    registry.counter("rate_limiter_decisions", "policy", policy, "decision", decision).increment();
  }
}
