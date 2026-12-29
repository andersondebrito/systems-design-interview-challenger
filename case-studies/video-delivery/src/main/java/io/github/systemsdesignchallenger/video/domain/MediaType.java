package io.github.systemsdesignchallenger.video.domain;

public record MediaType(String value) {
  public static final String MP4 = "video/mp4";

  public MediaType {
    if (!MP4.equals(value)) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Only video/mp4 is accepted");
    }
  }

  public static MediaType mp4() {
    return new MediaType(MP4);
  }
}
