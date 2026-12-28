package io.github.systemsdesignchallenger.search.domain;

import java.util.regex.Pattern;

public record TenantId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z][a-z0-9-]{1,31}$");

  public TenantId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Tenant id is invalid");
    }
  }

  public static TenantId parse(String raw) {
    return new TenantId(raw);
  }
}
