package io.github.systemsdesignchallenger.analytics.application.port;

import io.github.systemsdesignchallenger.analytics.domain.EventType;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalyticsStore {
  boolean insertAccepted(
      TenantId tenantId, UUID eventId, EventType eventType, Instant occurredAt, Instant acceptedAt);

  void insertOutbox(UUID eventId, TenantId tenantId, String partitionKey, String payload, Instant createdAt);

  int unpublishedCount();

  List<OutboxRecord> claimUnpublished(int batchSize);

  void markPublished(UUID eventId, Instant now);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, TenantId tenantId, Instant processedAt, String outcome);

  Optional<Instant> lockWatermark(int partitionId);

  void upsertWatermark(int partitionId, Instant watermark, Instant updatedAt);

  void incrementAggregate(
      TenantId tenantId, EventType eventType, Instant windowStart, Instant windowEnd, Instant updatedAt);

  void insertLate(
      UUID eventId,
      TenantId tenantId,
      EventType eventType,
      Instant occurredAt,
      Instant watermark,
      Instant quarantinedAt);

  void insertDeadLetter(UUID id, String payload, String reason, Instant recordedAt);

  List<AggregateRow> queryAggregates(TenantId tenantId, Instant from, Instant to, EventType type);

  List<AcceptedEvent> acceptedInWindow(TenantId tenantId, Instant from, Instant to, int limit);

  void deleteAggregates(TenantId tenantId, Instant from, Instant to);

  int deleteExpired(Instant cutoff);

  Diagnostics diagnostics();

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  record AggregateRow(EventType eventType, Instant windowStart, Instant windowEnd, long eventCount) {}

  record AcceptedEvent(UUID eventId, TenantId tenantId, EventType eventType, Instant occurredAt) {}

  record Diagnostics(int unpublished, int lateEvents, int deadLetters, int inboxRows) {}
}
