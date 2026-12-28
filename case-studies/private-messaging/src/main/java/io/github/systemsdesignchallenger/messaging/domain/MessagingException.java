package io.github.systemsdesignchallenger.messaging.domain;

public final class MessagingException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    CONFLICT,
    IDEMPOTENCY_CONFLICT
  }

  private final Kind kind;

  public MessagingException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
