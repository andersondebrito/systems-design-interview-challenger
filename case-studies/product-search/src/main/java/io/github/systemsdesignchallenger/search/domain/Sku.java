package io.github.systemsdesignchallenger.search.domain;

import java.util.regex.Pattern;

public record Sku(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9-]{1,31}$");

  public Sku {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "SKU is invalid");
    }
  }

  public static Sku parse(String raw) {
    return new Sku(raw);
  }
}
