package io.github.systemsdesignchallenger.notifications.domain;

public record IdempotencyKey(String value) {
  public IdempotencyKey {
    if (value == null || !value.matches("^[A-Za-z0-9._:-]{8,64}$")) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Idempotency-Key is invalid");
    }
  }

  public static IdempotencyKey parse(String value) {
    return new IdempotencyKey(value);
  }
}
