package io.github.systemsdesignchallenger.recruitment.domain;

public final class RecruitmentException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    STALE_VERSION,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    QUOTA_EXCEEDED
  }

  private final Kind kind;

  public RecruitmentException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
