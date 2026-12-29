package io.github.systemsdesignchallenger.video.adapters.out.metrics;

import io.github.systemsdesignchallenger.video.application.VideoMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerVideoMetrics implements VideoMetrics {
  private final MeterRegistry registry;

  public MicrometerVideoMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("video_operations", "action", action, "outcome", outcome).increment();
  }
}
