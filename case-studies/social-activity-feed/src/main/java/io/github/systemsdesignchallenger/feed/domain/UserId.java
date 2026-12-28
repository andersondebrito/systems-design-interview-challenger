package io.github.systemsdesignchallenger.feed.domain;

public record UserId(String value) {
  public UserId {
    if (value == null || !value.matches("^[a-z][a-z0-9-]{1,31}$")) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "User id is invalid");
    }
  }

  public static UserId parse(String raw) {
    return new UserId(raw);
  }
}
