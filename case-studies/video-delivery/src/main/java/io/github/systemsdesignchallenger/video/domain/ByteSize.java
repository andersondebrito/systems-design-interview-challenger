package io.github.systemsdesignchallenger.video.domain;

public record ByteSize(int value) {
  public ByteSize {
    if (value < 1) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Size must be at least 1 byte");
    }
  }

  public void requireAtMost(int maxBytes) {
    if (value > maxBytes) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Object exceeds the upload bound");
    }
  }
}
