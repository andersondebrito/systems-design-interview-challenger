package io.github.systemsdesignchallenger.analytics.adapters.out.metrics;

import io.github.systemsdesignchallenger.analytics.application.AnalyticsMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class MicrometerAnalyticsMetrics implements AnalyticsMetrics {
  private final MeterRegistry registry;
  private final AtomicInteger unpublished = new AtomicInteger();
  private final Timer processing;

  public MicrometerAnalyticsMetrics(MeterRegistry registry) {
    this.registry = registry;
    this.processing = Timer.builder("analytics_processing")
        .description("Aggregation processing time")
        .register(registry);
    registry.gauge("analytics_unpublished", unpublished);
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("analytics_operations", "action", action, "outcome", outcome).increment();
  }

  @Override
  public void recordProcessing(long nanos) {
    processing.record(nanos, TimeUnit.NANOSECONDS);
  }

  @Override
  public void setUnpublished(int unpublished) {
    this.unpublished.set(unpublished);
  }
}
