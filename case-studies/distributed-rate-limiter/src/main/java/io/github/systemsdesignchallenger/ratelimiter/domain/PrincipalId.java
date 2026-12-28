package io.github.systemsdesignchallenger.ratelimiter.domain;

import java.util.regex.Pattern;

public record PrincipalId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public PrincipalId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Principal is invalid");
    }
  }

  public static PrincipalId parse(String value) {
    return new PrincipalId(value);
  }
}
