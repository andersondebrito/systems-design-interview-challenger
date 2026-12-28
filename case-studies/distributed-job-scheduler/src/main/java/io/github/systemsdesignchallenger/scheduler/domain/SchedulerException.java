package io.github.systemsdesignchallenger.scheduler.domain;

public final class SchedulerException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    STALE_LEASE,
    TRANSIENT_FAILURE,
    PERMANENT_FAILURE
  }

  private final Kind kind;

  public SchedulerException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
