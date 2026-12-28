package io.github.systemsdesignchallenger.urlshortener.domain;

import java.time.Duration;

public final class UrlShortenerException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    INVALID_DESTINATION,
    INVALID_ALIAS,
    INVALID_CODE,
    INVALID_CURSOR,
    INVALID_IDEMPOTENCY,
    NOT_FOUND,
    GONE,
    ALIAS_TAKEN,
    DUPLICATE_CODE,
    DUPLICATE_IDEMPOTENCY,
    CODE_EXHAUSTED,
    RATE_LIMITED,
    IDEMPOTENCY_CONFLICT,
    VERSION_CONFLICT,
    PRECONDITION_REQUIRED,
    PAYLOAD_TOO_LARGE
  }

  private final Kind kind;
  private final Duration retryAfter;

  public UrlShortenerException(Kind kind, String message) {
    this(kind, message, null);
  }

  public UrlShortenerException(Kind kind, String message, Duration retryAfter) {
    super(message);
    this.kind = kind;
    this.retryAfter = retryAfter;
  }

  public Kind kind() {
    return kind;
  }

  public Duration retryAfter() {
    return retryAfter;
  }
}
