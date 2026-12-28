package io.github.systemsdesignchallenger.search.domain;

public record SearchQuery(String value) {
  public SearchQuery {
    if (value == null) {
      value = "";
    }
    String trimmed = value.trim();
    if (trimmed.length() > 80) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Query must be at most 80 characters");
    }
    if (trimmed.contains("{") || trimmed.contains("}") || trimmed.contains("\"")) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Query contains unsupported characters");
    }
    value = trimmed;
  }
}
