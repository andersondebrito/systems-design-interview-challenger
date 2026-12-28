package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Notification;
import java.time.Instant;
import java.util.UUID;

public record NotificationView(
    UUID id,
    String owner,
    String templateId,
    int templateVersion,
    String channel,
    String recipient,
    String status,
    long version,
    int attemptCount,
    Instant nextRetryAt,
    String lastError,
    Instant createdAt,
    Instant updatedAt) {

  public static NotificationView from(Notification notification) {
    return new NotificationView(
        notification.id(),
        notification.owner().value(),
        notification.templateId(),
        notification.templateVersion(),
        notification.channel().name(),
        notification.recipient().value(),
        notification.status().name(),
        notification.version(),
        notification.attemptCount(),
        notification.nextRetryAt(),
        notification.lastError(),
        notification.createdAt(),
        notification.updatedAt());
  }
}
