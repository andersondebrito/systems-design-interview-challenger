package io.github.systemsdesignchallenger.recruitment.adapters.out.metrics;

import io.github.systemsdesignchallenger.recruitment.application.RecruitmentMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerRecruitmentMetrics implements RecruitmentMetrics {
  private final MeterRegistry registry;

  public MicrometerRecruitmentMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("recruitment_operations", "action", action, "outcome", outcome).increment();
  }
}
