package io.github.systemsdesignchallenger.checkout.adapters.out.metrics;

import io.github.systemsdesignchallenger.checkout.application.CheckoutMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerCheckoutMetrics implements CheckoutMetrics {
  private final MeterRegistry registry;

  public MicrometerCheckoutMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("checkout_operations", "action", action, "outcome", outcome).increment();
  }
}
