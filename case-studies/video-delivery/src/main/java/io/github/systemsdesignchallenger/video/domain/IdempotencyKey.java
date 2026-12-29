package io.github.systemsdesignchallenger.video.domain;

public record IdempotencyKey(String value) {
  public IdempotencyKey {
    if (value == null || !value.matches("^[A-Za-z0-9._:-]{8,64}$")) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Idempotency-Key is invalid");
    }
  }
}
