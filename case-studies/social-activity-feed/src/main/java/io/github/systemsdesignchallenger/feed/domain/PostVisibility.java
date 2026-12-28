package io.github.systemsdesignchallenger.feed.domain;

public enum PostVisibility {
  PUBLIC,
  FOLLOWERS;

  public static PostVisibility parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return PUBLIC;
    }
    try {
      return PostVisibility.valueOf(raw);
    } catch (RuntimeException ex) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Post visibility is invalid");
    }
  }
}
