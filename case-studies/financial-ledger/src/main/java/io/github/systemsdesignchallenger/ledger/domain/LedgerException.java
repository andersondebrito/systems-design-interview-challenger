package io.github.systemsdesignchallenger.ledger.domain;

public final class LedgerException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    UNBALANCED,
    INSUFFICIENT_FUNDS,
    IDEMPOTENCY_CONFLICT,
    CURRENCY_MISMATCH,
    OVERFLOW
  }

  private final Kind kind;

  public LedgerException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
