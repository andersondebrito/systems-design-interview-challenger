package io.github.systemsdesignchallenger.dispatch.domain;

public final class DispatchException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    OFFER_EXPIRED,
    UNAVAILABLE
  }

  private final Kind kind;

  public DispatchException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
