package io.github.systemsdesignchallenger.notifications.domain;

import java.time.Instant;
import java.util.UUID;

public record Notification(
    UUID id,
    OwnerId owner,
    String templateId,
    int templateVersion,
    Channel channel,
    Recipient recipient,
    Payload payload,
    NotificationStatus status,
    long version,
    int attemptCount,
    Instant nextRetryAt,
    String lastError,
    String correlationId,
    Instant createdAt,
    Instant updatedAt) {

  public Notification {
    if (id == null || owner == null || templateId == null || templateVersion < 1 || channel == null
        || recipient == null || payload == null || status == null || version < 0 || attemptCount < 0
        || correlationId == null || correlationId.isBlank() || createdAt == null || updatedAt == null) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Notification is invalid");
    }
  }

  public static Notification accept(
      UUID id,
      OwnerId owner,
      Template template,
      Recipient recipient,
      Payload payload,
      String correlationId,
      Instant now) {
    template.render(payload);
    return new Notification(
        id, owner, template.id(), template.version(), template.channel(), recipient, payload,
        NotificationStatus.PENDING, 0L, 0, null, null, correlationId, now, now);
  }

  public boolean ownedBy(OwnerId actor) {
    return owner.equals(actor);
  }

  public String deliveryToken() {
    return id.toString();
  }

  public Notification markProcessing(Instant now) {
    if (status != NotificationStatus.PENDING && status != NotificationStatus.RETRY_SCHEDULED
        && status != NotificationStatus.PROCESSING) {
      throw illegal("Only a pending or scheduled notification can be processed");
    }
    return copy(NotificationStatus.PROCESSING, version + 1, attemptCount, null, lastError, now);
  }

  public Notification markSent(Instant now) {
    requireProcessing();
    return copy(NotificationStatus.SENT, version + 1, attemptCount + 1, null, null, now);
  }

  public Notification scheduleRetry(Instant now, Instant retryAt, String error) {
    requireProcessing();
    if (retryAt == null || !retryAt.isAfter(now)) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Retry time must be in the future");
    }
    return copy(NotificationStatus.RETRY_SCHEDULED, version + 1, attemptCount + 1, retryAt, trim(error), now);
  }

  public Notification markFailed(Instant now, String error) {
    if (status != NotificationStatus.PROCESSING && status != NotificationStatus.PENDING) {
      throw illegal("Only a pending or processing notification can fail");
    }
    int attempts = status == NotificationStatus.PROCESSING ? attemptCount + 1 : attemptCount;
    return copy(NotificationStatus.FAILED, version + 1, attempts, null, trim(error), now);
  }

  public Notification markUnknown(Instant now, String error) {
    requireProcessing();
    return copy(NotificationStatus.UNKNOWN, version + 1, attemptCount + 1, null, trim(error), now);
  }

  public Notification reopenForRetry(Instant now) {
    if (status != NotificationStatus.FAILED) {
      throw illegal("Only a failed notification can be retried");
    }
    return copy(NotificationStatus.PENDING, version + 1, attemptCount, null, lastError, now);
  }

  private void requireProcessing() {
    if (status != NotificationStatus.PROCESSING) {
      throw illegal("Notification is not processing");
    }
  }

  private Notification copy(
      NotificationStatus next, long nextVersion, int attempts, Instant retryAt, String error, Instant now) {
    return new Notification(
        id, owner, templateId, templateVersion, channel, recipient, payload,
        next, nextVersion, attempts, retryAt, error, correlationId, createdAt, now);
  }

  private static String trim(String error) {
    if (error == null) {
      return null;
    }
    return error.length() <= 128 ? error : error.substring(0, 128);
  }

  private static NotificationException illegal(String message) {
    return new NotificationException(NotificationException.Kind.ILLEGAL_TRANSITION, message);
  }
}
