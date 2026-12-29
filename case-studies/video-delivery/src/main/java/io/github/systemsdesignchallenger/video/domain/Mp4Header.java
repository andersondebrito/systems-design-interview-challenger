package io.github.systemsdesignchallenger.video.domain;

public final class Mp4Header {
  private Mp4Header() {}

  public static void requireFtyp(byte[] prefix) {
    if (prefix == null || prefix.length < 8) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Object is not an MP4 container");
    }
    if (prefix[4] != 'f' || prefix[5] != 't' || prefix[6] != 'y' || prefix[7] != 'p') {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Object is not an MP4 container");
    }
  }
}
