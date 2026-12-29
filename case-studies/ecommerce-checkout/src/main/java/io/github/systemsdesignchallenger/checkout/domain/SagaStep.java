package io.github.systemsdesignchallenger.checkout.domain;

public enum SagaStep {
  RESERVE,
  CHARGE,
  RELEASE,
  VOID
}
