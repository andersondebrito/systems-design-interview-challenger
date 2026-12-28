package io.github.systemsdesignchallenger.reservations.domain;

import java.util.regex.Pattern;

public record IdempotencyKey(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,64}$");

  public IdempotencyKey {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new ReservationException(ReservationException.Kind.INVALID_REQUEST, "Idempotency-Key is invalid");
    }
  }

  public static IdempotencyKey parse(String value) {
    return new IdempotencyKey(value);
  }
}
