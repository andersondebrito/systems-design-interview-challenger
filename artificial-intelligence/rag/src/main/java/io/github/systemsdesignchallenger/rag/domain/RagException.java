package io.github.systemsdesignchallenger.rag.domain;

public final class RagException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    UNAVAILABLE
  }

  private final Kind kind;

  public RagException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
