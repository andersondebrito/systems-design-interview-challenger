package io.github.systemsdesignchallenger.scheduler.domain;

public record IdempotencyKey(String value) {
  public IdempotencyKey {
    if (value == null || !value.matches("^[A-Za-z0-9._-]{8,64}$")) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Idempotency key is invalid");
    }
  }

  public static IdempotencyKey parse(String raw) {
    return new IdempotencyKey(raw);
  }
}
