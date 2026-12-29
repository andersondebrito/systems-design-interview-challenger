package io.github.systemsdesignchallenger.payment.domain;

public enum ProviderOutcome {
  AUTHORIZED,
  CAPTURED,
  REFUNDED,
  DECLINED,
  UNKNOWN,
  MISSING
}
