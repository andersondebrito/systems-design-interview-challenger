package io.github.systemsdesignchallenger.checkout.domain;

public enum PaymentOutcome {
  CAPTURED,
  DECLINED,
  VOIDED,
  AMBIGUOUS,
  MISSING
}
