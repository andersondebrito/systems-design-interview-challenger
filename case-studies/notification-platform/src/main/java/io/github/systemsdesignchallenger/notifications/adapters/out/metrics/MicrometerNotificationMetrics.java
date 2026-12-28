package io.github.systemsdesignchallenger.notifications.adapters.out.metrics;

import io.github.systemsdesignchallenger.notifications.application.NotificationMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class MicrometerNotificationMetrics implements NotificationMetrics {
  private final MeterRegistry registry;
  private final Map<String, AtomicInteger> backlog = new ConcurrentHashMap<>();

  public MicrometerNotificationMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("notification_operations", "action", action, "outcome", outcome).increment();
  }

  @Override
  public void backlog(String status, int count) {
    backlog.computeIfAbsent(status, key -> {
      AtomicInteger value = new AtomicInteger();
      registry.gauge("notification_backlog", java.util.List.of(io.micrometer.core.instrument.Tag.of("status", key)), value);
      return value;
    }).set(count);
  }
}
