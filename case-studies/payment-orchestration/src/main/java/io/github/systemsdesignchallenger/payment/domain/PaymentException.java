package io.github.systemsdesignchallenger.payment.domain;

public final class PaymentException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    UNAUTHORIZED_WEBHOOK
  }

  private final Kind kind;

  public PaymentException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
