package io.github.systemsdesignchallenger.feed.domain;

public record PostText(String value) {
  public static final int MAX_LENGTH = 500;

  public PostText {
    if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Post text is invalid");
    }
  }
}
