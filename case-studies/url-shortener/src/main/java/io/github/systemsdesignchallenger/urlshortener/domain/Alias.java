package io.github.systemsdesignchallenger.urlshortener.domain;

import java.util.regex.Pattern;

public record Alias(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9_-]{3,32}$");

  public Alias {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw invalid("Alias must be 3 to 32 characters of letters, digits, underscore, or hyphen");
    }
    if (ReservedCodes.isReserved(value)) {
      throw invalid("Alias is reserved");
    }
  }

  public static Alias parse(String raw) {
    return new Alias(raw);
  }

  private static UrlShortenerException invalid(String message) {
    return new UrlShortenerException(UrlShortenerException.Kind.INVALID_ALIAS, message);
  }
}
