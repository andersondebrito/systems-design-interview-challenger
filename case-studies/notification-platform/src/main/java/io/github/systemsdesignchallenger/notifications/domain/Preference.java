package io.github.systemsdesignchallenger.notifications.domain;

public record Preference(String recipient, Channel channel, boolean optedIn) {
  public Preference {
    if (recipient == null || recipient.isBlank() || channel == null) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Preference is invalid");
    }
  }

  public void requireConsent() {
    if (!optedIn) {
      throw new NotificationException(NotificationException.Kind.OPTED_OUT, "Recipient opted out");
    }
  }
}
