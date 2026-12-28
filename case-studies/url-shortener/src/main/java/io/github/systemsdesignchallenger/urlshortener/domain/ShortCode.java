package io.github.systemsdesignchallenger.urlshortener.domain;

import java.util.regex.Pattern;

public record ShortCode(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,32}$");

  public ShortCode {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_CODE, "Short code is invalid");
    }
  }

  public static boolean isWellFormed(String raw) {
    return raw != null && PATTERN.matcher(raw).matches();
  }

  public static ShortCode parse(String raw) {
    return new ShortCode(raw);
  }
}
