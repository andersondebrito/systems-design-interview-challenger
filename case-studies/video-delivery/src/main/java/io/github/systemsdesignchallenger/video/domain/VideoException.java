package io.github.systemsdesignchallenger.video.domain;

public final class VideoException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    ILLEGAL_TRANSITION,
    IDEMPOTENCY_CONFLICT,
    UNAVAILABLE
  }

  private final Kind kind;

  public VideoException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
