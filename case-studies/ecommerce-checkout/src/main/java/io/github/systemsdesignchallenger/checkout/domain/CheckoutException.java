package io.github.systemsdesignchallenger.checkout.domain;

public final class CheckoutException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    TAMPERED_PRICE,
    INSUFFICIENT_STOCK
  }

  private final Kind kind;

  public CheckoutException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
