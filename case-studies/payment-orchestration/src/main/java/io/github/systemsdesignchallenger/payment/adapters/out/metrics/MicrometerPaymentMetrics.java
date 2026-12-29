package io.github.systemsdesignchallenger.payment.adapters.out.metrics;

import io.github.systemsdesignchallenger.payment.application.PaymentMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerPaymentMetrics implements PaymentMetrics {
  private final MeterRegistry registry;

  public MicrometerPaymentMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("payment_operations", "action", action, "outcome", outcome).increment();
  }
}
