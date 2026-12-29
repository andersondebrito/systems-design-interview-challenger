package io.github.systemsdesignchallenger.checkout.domain;

public enum CheckoutStatus {
  NEW,
  RESERVING,
  RESERVED,
  PAYMENT_PENDING,
  COMPLETED,
  COMPENSATING,
  CANCELLED,
  FAILED,
  RECONCILIATION_REQUIRED;

  public boolean terminal() {
    return this == COMPLETED || this == CANCELLED || this == FAILED;
  }

  public boolean cancellable() {
    return this == NEW || this == RESERVING || this == RESERVED || this == PAYMENT_PENDING;
  }
}
