package io.github.systemsdesignchallenger.urlshortener.domain;

import java.util.regex.Pattern;

public record IdempotencyKey(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{8,64}$");

  public IdempotencyKey {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new UrlShortenerException(
          UrlShortenerException.Kind.INVALID_IDEMPOTENCY,
          "Idempotency-Key must be 8 to 64 characters of letters, digits, dot, underscore, colon, or hyphen");
    }
  }

  public static IdempotencyKey parse(String raw) {
    return new IdempotencyKey(raw);
  }
}
