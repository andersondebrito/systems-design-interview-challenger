package io.github.systemsdesignchallenger.ratelimiter.domain;

public final class RateLimitException extends RuntimeException {
  public enum Kind {
    INVALID_REQUEST,
    UNKNOWN_POLICY,
    DENIED,
    UNAVAILABLE
  }

  private final Kind kind;
  private final AdmissionDecision decision;

  public RateLimitException(Kind kind, String message) {
    this(kind, message, null);
  }

  public RateLimitException(Kind kind, String message, AdmissionDecision decision) {
    super(message);
    this.kind = kind;
    this.decision = decision;
  }

  public Kind kind() {
    return kind;
  }

  public AdmissionDecision decision() {
    return decision;
  }
}
