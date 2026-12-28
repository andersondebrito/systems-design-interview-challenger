package io.github.systemsdesignchallenger.search.domain;

public record ProductText(String value) {
  public ProductText {
    if (value == null) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Text is required");
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty() || trimmed.length() > 120) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Name must be 1 to 120 characters");
    }
    value = trimmed;
  }
}
