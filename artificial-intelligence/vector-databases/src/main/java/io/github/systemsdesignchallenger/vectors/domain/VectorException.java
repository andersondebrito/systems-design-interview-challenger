package io.github.systemsdesignchallenger.vectors.domain;

public final class VectorException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    UNAVAILABLE
  }

  private final Kind kind;

  public VectorException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
