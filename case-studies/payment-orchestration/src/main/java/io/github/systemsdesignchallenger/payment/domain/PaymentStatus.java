package io.github.systemsdesignchallenger.payment.domain;

public enum PaymentStatus {
  CREATED,
  AUTH_PENDING,
  AUTHORIZED,
  CAPTURED,
  DECLINED,
  UNKNOWN,
  REFUNDED;

  public boolean terminal() {
    return this == DECLINED || this == REFUNDED;
  }
}
