package io.github.systemsdesignchallenger.ledger.application;

public interface LedgerMetrics {
  void record(String action, String outcome);
}
