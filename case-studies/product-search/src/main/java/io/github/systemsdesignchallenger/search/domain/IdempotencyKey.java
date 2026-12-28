package io.github.systemsdesignchallenger.search.domain;

import java.util.regex.Pattern;

public record IdempotencyKey(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,64}$");

  public IdempotencyKey {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Idempotency key is invalid");
    }
  }

  public static IdempotencyKey parse(String raw) {
    return new IdempotencyKey(raw);
  }
}
