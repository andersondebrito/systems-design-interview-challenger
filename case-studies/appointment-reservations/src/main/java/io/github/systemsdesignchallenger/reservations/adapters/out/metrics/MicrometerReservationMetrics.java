package io.github.systemsdesignchallenger.reservations.adapters.out.metrics;

import io.github.systemsdesignchallenger.reservations.application.ReservationMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerReservationMetrics implements ReservationMetrics {
  private final MeterRegistry registry;

  public MicrometerReservationMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("reservation_operations", "action", action, "outcome", outcome).increment();
  }
}
