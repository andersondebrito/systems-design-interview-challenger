package io.github.systemsdesignchallenger.video.domain;

public record OwnerId(String value) {
  public OwnerId {
    if (value == null || !value.matches("^[a-z0-9][a-z0-9-]{0,31}$")) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Owner id is invalid");
    }
  }

  public static OwnerId parse(String value) {
    return new OwnerId(value);
  }
}
