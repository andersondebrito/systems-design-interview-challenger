package io.github.systemsdesignchallenger.search.domain;

import java.util.regex.Pattern;

public record Category(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z][a-z0-9-]{1,31}$");

  public Category {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Category is invalid");
    }
  }

  public static Category parse(String raw) {
    return new Category(raw);
  }
}
