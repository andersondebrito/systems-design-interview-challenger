package io.github.systemsdesignchallenger.search.domain;

import java.util.regex.Pattern;

public record Username(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z][a-z0-9-]{1,31}$");

  public Username {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Username is invalid");
    }
  }

  public static Username parse(String raw) {
    return new Username(raw);
  }
}
