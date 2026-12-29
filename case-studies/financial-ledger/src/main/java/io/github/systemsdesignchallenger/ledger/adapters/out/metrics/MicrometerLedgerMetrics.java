package io.github.systemsdesignchallenger.ledger.adapters.out.metrics;

import io.github.systemsdesignchallenger.ledger.application.LedgerMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerLedgerMetrics implements LedgerMetrics {
  private final MeterRegistry registry;

  public MicrometerLedgerMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void record(String action, String outcome) {
    registry.counter("ledger_operations", "action", action, "outcome", outcome).increment();
  }
}
