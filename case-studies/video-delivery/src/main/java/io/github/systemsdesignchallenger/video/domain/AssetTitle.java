package io.github.systemsdesignchallenger.video.domain;

public record AssetTitle(String value) {
  public AssetTitle {
    if (value == null) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Title is required");
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty() || trimmed.length() > 80) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Title must be 1 to 80 characters");
    }
    value = trimmed;
  }
}
