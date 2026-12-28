package io.github.systemsdesignchallenger.feed.domain;

public enum AccountVisibility {
  PUBLIC,
  PRIVATE;

  public static AccountVisibility parse(String raw) {
    try {
      return AccountVisibility.valueOf(raw);
    } catch (RuntimeException ex) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Account visibility is invalid");
    }
  }
}
