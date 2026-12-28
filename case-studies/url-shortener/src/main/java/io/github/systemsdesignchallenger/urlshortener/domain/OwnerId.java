package io.github.systemsdesignchallenger.urlshortener.domain;

import java.util.regex.Pattern;

public record OwnerId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,63}$");

  public OwnerId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "Owner id is invalid");
    }
  }

  public static OwnerId parse(String value) {
    return new OwnerId(value);
  }
}
