package io.github.systemsdesignchallenger.notifications.domain;

public record Recipient(Channel channel, String value) {
  public Recipient {
    if (channel == null || value == null || value.length() > 64) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Recipient is invalid");
    }
    boolean valid = switch (channel) {
      case EMAIL -> value.matches("^[a-z0-9._-]{1,32}@example\\.test$");
      case SMS -> value.matches("^\\+1555[0-9]{4}$");
      case PUSH -> value.matches("^device-[a-z0-9-]{1,24}$");
    };
    if (!valid) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Recipient is invalid");
    }
  }

  public static Recipient parse(Channel channel, String value) {
    return new Recipient(channel, value);
  }
}
