package io.github.systemsdesignchallenger.notifications.domain;

public record OwnerId(String value) {
  public OwnerId {
    if (value == null || !value.matches("^[a-z0-9][a-z0-9-]{0,31}$")) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Owner is invalid");
    }
  }

  public static OwnerId parse(String value) {
    return new OwnerId(value);
  }
}
