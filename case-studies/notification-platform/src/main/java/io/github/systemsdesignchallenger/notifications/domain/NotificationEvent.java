package io.github.systemsdesignchallenger.notifications.domain;

import java.time.Instant;
import java.util.UUID;

public record NotificationEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    String correlationId,
    UUID notificationId,
    String recipient,
    String status) {

  public static final int VERSION = 1;
  public static final String ACCEPTED = "notification.accepted";
  public static final String RETRY_DUE = "notification.retry_due";
  public static final String RETRY_SCHEDULED = "notification.retry_scheduled";
  public static final String SENT = "notification.sent";
  public static final String FAILED = "notification.failed";
  public static final String UNKNOWN = "notification.unknown";

  public NotificationEvent {
    if (eventId == null || eventType == null || eventType.isBlank() || eventVersion < 1 || occurredAt == null
        || correlationId == null || correlationId.isBlank() || notificationId == null
        || recipient == null || recipient.isBlank() || status == null || status.isBlank()) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Event is invalid");
    }
  }
}
