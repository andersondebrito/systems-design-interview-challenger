package io.github.systemsdesignchallenger.mcp.domain;

public final class McpException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    UNAVAILABLE
  }

  private final Kind kind;

  public McpException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }
}
