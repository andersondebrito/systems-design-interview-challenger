package io.github.systemsdesignchallenger.search.domain;

public enum Visibility {
  PUBLIC,
  TENANT;

  public static Visibility parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return TENANT;
    }
    try {
      return Visibility.valueOf(raw);
    } catch (RuntimeException ex) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Visibility is invalid");
    }
  }
}
