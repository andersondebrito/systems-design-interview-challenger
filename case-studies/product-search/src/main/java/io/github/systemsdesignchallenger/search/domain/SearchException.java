package io.github.systemsdesignchallenger.search.domain;

public final class SearchException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    CONFLICT,
    FORBIDDEN,
    UNAVAILABLE
  }

  private final Kind kind;

  public SearchException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
