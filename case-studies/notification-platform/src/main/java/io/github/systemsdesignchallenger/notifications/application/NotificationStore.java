package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.Notification;
import io.github.systemsdesignchallenger.notifications.domain.NotificationEvent;
import io.github.systemsdesignchallenger.notifications.domain.OwnerId;
import io.github.systemsdesignchallenger.notifications.domain.Preference;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;
import io.github.systemsdesignchallenger.notifications.domain.Template;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface NotificationStore {
  Optional<Template> findTemplate(String id, int version, Channel channel);

  Optional<Preference> findPreference(String recipient, Channel channel);

  void insert(Notification notification);

  Optional<Notification> find(UUID id);

  Optional<Notification> lock(UUID id);

  boolean updateIfVersion(Notification notification, long expectedVersion);

  List<Notification> claimDueRetries(Instant now, int batchSize);

  List<Notification> claimStaleProcessing(Instant staleBefore, int batchSize);

  Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key);

  void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now);

  void insertAttempt(UUID notificationId, int attemptNo, ProviderOutcome outcome, String token, Instant now);

  void insertOutbox(NotificationEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int batchSize);

  void markPublished(UUID eventId, Instant now);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, Instant now);

  void insertDeadLetter(UUID eventId, UUID notificationId, String reason, String payload, Instant now);

  Optional<DeadLetter> findDeadLetter(UUID eventId);

  java.util.List<DeadLetter> listDeadLetters();

  void markDeadLetterReplayed(UUID eventId, Instant now);

  void insertAudit(UUID id, UUID notificationId, String actorId, String action, Instant now);

  Map<String, Integer> countByStatus();

  int unpublishedCount();

  int deadLetterCount();

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  record DeadLetter(UUID eventId, UUID notificationId, String reason, String payload, Instant replayedAt) {}
}
