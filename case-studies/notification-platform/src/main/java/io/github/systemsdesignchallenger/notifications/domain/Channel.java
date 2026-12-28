package io.github.systemsdesignchallenger.notifications.domain;

public enum Channel {
  EMAIL,
  SMS,
  PUSH;

  public static Channel parse(String raw) {
    if (raw == null) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Channel is required");
    }
    try {
      return Channel.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Channel is invalid");
    }
  }

  public boolean supportsIdempotencyToken() {
    return this != SMS;
  }
}
