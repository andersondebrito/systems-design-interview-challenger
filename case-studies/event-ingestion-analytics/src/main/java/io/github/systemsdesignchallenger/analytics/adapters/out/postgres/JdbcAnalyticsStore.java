package io.github.systemsdesignchallenger.analytics.adapters.out.postgres;

import io.github.systemsdesignchallenger.analytics.application.port.AnalyticsStore;
import io.github.systemsdesignchallenger.analytics.domain.EventType;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcAnalyticsStore implements AnalyticsStore {
  private final JdbcClient jdbc;

  public JdbcAnalyticsStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean insertAccepted(
      TenantId tenantId, UUID eventId, EventType eventType, Instant occurredAt, Instant acceptedAt) {
    int inserted = jdbc.sql("""
            INSERT INTO accepted_events (tenant_id, event_id, event_type, occurred_at, accepted_at)
            VALUES (:tenant, :id, :type, :occurred, :accepted)
            ON CONFLICT (tenant_id, event_id) DO NOTHING
            """)
        .param("tenant", tenantId.value())
        .param("id", eventId)
        .param("type", eventType.name())
        .param("occurred", Timestamp.from(occurredAt))
        .param("accepted", Timestamp.from(acceptedAt))
        .update();
    return inserted == 1;
  }

  @Override
  public void insertOutbox(UUID eventId, TenantId tenantId, String partitionKey, String payload, Instant createdAt) {
    jdbc.sql("""
            INSERT INTO outbox (event_id, tenant_id, partition_key, payload, created_at)
            VALUES (:id, :tenant, :key, :payload, :created)
            """)
        .param("id", eventId)
        .param("tenant", tenantId.value())
        .param("key", partitionKey)
        .param("payload", payload)
        .param("created", Timestamp.from(createdAt))
        .update();
  }

  @Override
  public int unpublishedCount() {
    return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int batchSize) {
    return jdbc.sql("""
            SELECT event_id, partition_key, payload
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """)
        .param("batch", batchSize)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class), rs.getString("partition_key"), rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("""
            UPDATE outbox SET published_at = :now, last_error = NULL
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("UPDATE outbox SET last_error = :error WHERE event_id = :id AND published_at IS NULL")
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, TenantId tenantId, Instant processedAt, String outcome) {
    int inserted = jdbc.sql("""
            INSERT INTO consumer_inbox (event_id, tenant_id, processed_at, outcome)
            VALUES (:id, :tenant, :now, :outcome)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("tenant", tenantId.value())
        .param("now", Timestamp.from(processedAt))
        .param("outcome", outcome)
        .update();
    return inserted == 1;
  }

  @Override
  public Optional<Instant> lockWatermark(int partitionId) {
    return jdbc.sql("""
            SELECT watermark FROM partition_watermarks WHERE partition_id = :partition FOR UPDATE
            """)
        .param("partition", partitionId)
        .query(Timestamp.class)
        .optional()
        .map(Timestamp::toInstant);
  }

  @Override
  public void upsertWatermark(int partitionId, Instant watermark, Instant updatedAt) {
    jdbc.sql("""
            INSERT INTO partition_watermarks (partition_id, watermark, updated_at)
            VALUES (:partition, :watermark, :updated)
            ON CONFLICT (partition_id) DO UPDATE
            SET watermark = EXCLUDED.watermark, updated_at = EXCLUDED.updated_at
            """)
        .param("partition", partitionId)
        .param("watermark", Timestamp.from(watermark))
        .param("updated", Timestamp.from(updatedAt))
        .update();
  }

  @Override
  public void incrementAggregate(
      TenantId tenantId, EventType eventType, Instant windowStart, Instant windowEnd, Instant updatedAt) {
    jdbc.sql("""
            INSERT INTO window_aggregates (tenant_id, event_type, window_start, window_end, event_count, updated_at)
            VALUES (:tenant, :type, :start, :end, 1, :updated)
            ON CONFLICT (tenant_id, event_type, window_start) DO UPDATE
            SET event_count = window_aggregates.event_count + 1, updated_at = EXCLUDED.updated_at
            """)
        .param("tenant", tenantId.value())
        .param("type", eventType.name())
        .param("start", Timestamp.from(windowStart))
        .param("end", Timestamp.from(windowEnd))
        .param("updated", Timestamp.from(updatedAt))
        .update();
  }

  @Override
  public void insertLate(
      UUID eventId,
      TenantId tenantId,
      EventType eventType,
      Instant occurredAt,
      Instant watermark,
      Instant quarantinedAt) {
    jdbc.sql("""
            INSERT INTO late_events (event_id, tenant_id, event_type, occurred_at, watermark, quarantined_at)
            VALUES (:id, :tenant, :type, :occurred, :watermark, :quarantined)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("tenant", tenantId.value())
        .param("type", eventType.name())
        .param("occurred", Timestamp.from(occurredAt))
        .param("watermark", Timestamp.from(watermark))
        .param("quarantined", Timestamp.from(quarantinedAt))
        .update();
  }

  @Override
  public void insertDeadLetter(UUID id, String payload, String reason, Instant recordedAt) {
    jdbc.sql("""
            INSERT INTO dead_letters (id, payload, reason, recorded_at)
            VALUES (:id, :payload, :reason, :recorded)
            """)
        .param("id", id)
        .param("payload", payload)
        .param("reason", reason)
        .param("recorded", Timestamp.from(recordedAt))
        .update();
  }

  @Override
  public List<AggregateRow> queryAggregates(TenantId tenantId, Instant from, Instant to, EventType type) {
    if (type == null) {
      return jdbc.sql("""
              SELECT event_type, window_start, window_end, event_count
              FROM window_aggregates
              WHERE tenant_id = :tenant AND window_start >= :from AND window_start < :to
              ORDER BY window_start, event_type
              """)
          .param("tenant", tenantId.value())
          .param("from", Timestamp.from(from))
          .param("to", Timestamp.from(to))
          .query((rs, row) -> new AggregateRow(
              EventType.parse(rs.getString("event_type")),
              rs.getTimestamp("window_start").toInstant(),
              rs.getTimestamp("window_end").toInstant(),
              rs.getLong("event_count")))
          .list();
    }
    return jdbc.sql("""
            SELECT event_type, window_start, window_end, event_count
            FROM window_aggregates
            WHERE tenant_id = :tenant AND event_type = :type
              AND window_start >= :from AND window_start < :to
            ORDER BY window_start, event_type
            """)
        .param("tenant", tenantId.value())
        .param("type", type.name())
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .query((rs, row) -> new AggregateRow(
            EventType.parse(rs.getString("event_type")),
            rs.getTimestamp("window_start").toInstant(),
            rs.getTimestamp("window_end").toInstant(),
            rs.getLong("event_count")))
        .list();
  }

  @Override
  public List<AcceptedEvent> acceptedInWindow(TenantId tenantId, Instant from, Instant to, int limit) {
    return jdbc.sql("""
            SELECT event_id, tenant_id, event_type, occurred_at
            FROM accepted_events
            WHERE tenant_id = :tenant AND occurred_at >= :from AND occurred_at < :to
            ORDER BY occurred_at, event_id
            LIMIT :limit
            """)
        .param("tenant", tenantId.value())
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .param("limit", limit)
        .query((rs, row) -> new AcceptedEvent(
            rs.getObject("event_id", UUID.class),
            TenantId.parse(rs.getString("tenant_id")),
            EventType.parse(rs.getString("event_type")),
            rs.getTimestamp("occurred_at").toInstant()))
        .list();
  }

  @Override
  public void deleteAggregates(TenantId tenantId, Instant from, Instant to) {
    jdbc.sql("""
            DELETE FROM window_aggregates
            WHERE tenant_id = :tenant AND window_start >= :from AND window_start < :to
            """)
        .param("tenant", tenantId.value())
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .update();
  }

  @Override
  public int deleteExpired(Instant cutoff) {
    int deleted = 0;
    deleted += jdbc.sql("DELETE FROM window_aggregates WHERE window_end < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    deleted += jdbc.sql("DELETE FROM late_events WHERE quarantined_at < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    deleted += jdbc.sql("DELETE FROM dead_letters WHERE recorded_at < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    deleted += jdbc.sql("DELETE FROM consumer_inbox WHERE processed_at < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    deleted += jdbc.sql("DELETE FROM outbox WHERE created_at < :cutoff AND published_at IS NOT NULL")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    deleted += jdbc.sql("DELETE FROM accepted_events WHERE accepted_at < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
    return deleted;
  }

  @Override
  public Diagnostics diagnostics() {
    return new Diagnostics(
        unpublishedCount(),
        jdbc.sql("SELECT count(*) FROM late_events").query(Integer.class).single(),
        jdbc.sql("SELECT count(*) FROM dead_letters").query(Integer.class).single(),
        jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single());
  }
}
