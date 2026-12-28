package io.github.systemsdesignchallenger.notifications.domain;

public final class NotificationException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    OPTED_OUT
  }

  private final Kind kind;

  public NotificationException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
