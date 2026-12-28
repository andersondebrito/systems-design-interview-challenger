package io.github.systemsdesignchallenger.search.domain;

public record ProductDescription(String value) {
  public ProductDescription {
    if (value == null) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Description is required");
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty() || trimmed.length() > 500) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Description must be 1 to 500 characters");
    }
    value = trimmed;
  }
}
