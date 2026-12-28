package io.github.systemsdesignchallenger.notifications.adapters.out.postgres;

import io.github.systemsdesignchallenger.notifications.application.NotificationStore;
import io.github.systemsdesignchallenger.notifications.application.StoredResponse;
import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.Notification;
import io.github.systemsdesignchallenger.notifications.domain.NotificationEvent;
import io.github.systemsdesignchallenger.notifications.domain.NotificationStatus;
import io.github.systemsdesignchallenger.notifications.domain.OwnerId;
import io.github.systemsdesignchallenger.notifications.domain.Payload;
import io.github.systemsdesignchallenger.notifications.domain.Preference;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;
import io.github.systemsdesignchallenger.notifications.domain.Recipient;
import io.github.systemsdesignchallenger.notifications.domain.Template;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public final class JdbcNotificationStore implements NotificationStore {
  private final JdbcClient jdbc;
  private final ObjectMapper mapper;

  public JdbcNotificationStore(JdbcClient jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  @Override
  public Optional<Template> findTemplate(String id, int version, Channel channel) {
    return jdbc.sql("""
            SELECT id, version, channel, body, required_keys
            FROM templates WHERE id = :id AND version = :version AND channel = :channel
            """)
        .param("id", id)
        .param("version", version)
        .param("channel", channel.name())
        .query((rs, row) -> Template.of(
            rs.getString("id"),
            rs.getInt("version"),
            Channel.parse(rs.getString("channel")),
            rs.getString("body"),
            rs.getString("required_keys")))
        .optional();
  }

  @Override
  public Optional<Preference> findPreference(String recipient, Channel channel) {
    return jdbc.sql("""
            SELECT recipient, channel, opted_in FROM preferences
            WHERE recipient = :recipient AND channel = :channel
            """)
        .param("recipient", recipient)
        .param("channel", channel.name())
        .query((rs, row) -> new Preference(
            rs.getString("recipient"), Channel.parse(rs.getString("channel")), rs.getBoolean("opted_in")))
        .optional();
  }

  @Override
  public void insert(Notification notification) {
    jdbc.sql("""
            INSERT INTO notifications
              (id, owner_id, template_id, template_version, channel, recipient, payload_json, status, version,
               attempt_count, next_retry_at, last_error, correlation_id, created_at, updated_at)
            VALUES
              (:id, :owner, :templateId, :templateVersion, :channel, :recipient, :payload, :status, :version,
               :attempts, :retryAt, :error, :correlation, :createdAt, :updatedAt)
            """)
        .param("id", notification.id())
        .param("owner", notification.owner().value())
        .param("templateId", notification.templateId())
        .param("templateVersion", notification.templateVersion())
        .param("channel", notification.channel().name())
        .param("recipient", notification.recipient().value())
        .param("payload", write(notification.payload().asMap()))
        .param("status", notification.status().name())
        .param("version", notification.version())
        .param("attempts", notification.attemptCount())
        .param("retryAt", timestamp(notification.nextRetryAt()))
        .param("error", notification.lastError())
        .param("correlation", notification.correlationId())
        .param("createdAt", Timestamp.from(notification.createdAt()))
        .param("updatedAt", Timestamp.from(notification.updatedAt()))
        .update();
  }

  @Override
  public Optional<Notification> find(UUID id) {
    return jdbc.sql(select() + " WHERE id = :id").param("id", id).query(this::map).optional();
  }

  @Override
  public Optional<Notification> lock(UUID id) {
    return jdbc.sql(select() + " WHERE id = :id FOR UPDATE").param("id", id).query(this::map).optional();
  }

  @Override
  public boolean updateIfVersion(Notification notification, long expectedVersion) {
    int updated = jdbc.sql("""
            UPDATE notifications
            SET status = :status, version = :version, attempt_count = :attempts, next_retry_at = :retryAt,
                last_error = :error, updated_at = :updatedAt
            WHERE id = :id AND version = :expected
            """)
        .param("status", notification.status().name())
        .param("version", notification.version())
        .param("attempts", notification.attemptCount())
        .param("retryAt", timestamp(notification.nextRetryAt()))
        .param("error", notification.lastError())
        .param("updatedAt", Timestamp.from(notification.updatedAt()))
        .param("id", notification.id())
        .param("expected", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public List<Notification> claimDueRetries(Instant now, int batchSize) {
    return jdbc.sql(select() + """
             WHERE status = 'RETRY_SCHEDULED' AND next_retry_at <= :now
             ORDER BY next_retry_at, id
             LIMIT :batch
             FOR UPDATE SKIP LOCKED
            """)
        .param("now", Timestamp.from(now))
        .param("batch", batchSize)
        .query(this::map)
        .list();
  }

  @Override
  public List<Notification> claimStaleProcessing(Instant staleBefore, int batchSize) {
    return jdbc.sql(select() + """
             WHERE status = 'PROCESSING' AND updated_at <= :stale
             ORDER BY updated_at, id
             LIMIT :batch
             FOR UPDATE SKIP LOCKED
            """)
        .param("stale", Timestamp.from(staleBefore))
        .param("batch", batchSize)
        .query(this::map)
        .list();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE owner_id = :owner AND action = :action AND idempotency_key = :key
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(
            rs.getString("request_hash"), rs.getInt("response_status"), rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (owner_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES (:owner, :action, :key, :hash, :status, :body, :createdAt)
            ON CONFLICT (owner_id, action, idempotency_key) DO NOTHING
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("createdAt", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertAttempt(UUID notificationId, int attemptNo, ProviderOutcome outcome, String token, Instant now) {
    jdbc.sql("""
            INSERT INTO delivery_attempts (id, notification_id, attempt_no, outcome, provider_token, created_at)
            VALUES (:id, :notificationId, :attemptNo, :outcome, :token, :createdAt)
            ON CONFLICT (notification_id, attempt_no) DO NOTHING
            """)
        .param("id", UUID.randomUUID())
        .param("notificationId", notificationId)
        .param("attemptNo", attemptNo)
        .param("outcome", outcome.name())
        .param("token", token)
        .param("createdAt", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertOutbox(NotificationEvent event, String payload) {
    jdbc.sql("""
            INSERT INTO outbox
              (event_id, event_type, event_version, aggregate_id, partition_key, payload, created_at)
            VALUES (:id, :type, :version, :aggregate, :key, :payload, :createdAt)
            """)
        .param("id", event.eventId())
        .param("type", event.eventType())
        .param("version", event.eventVersion())
        .param("aggregate", event.notificationId())
        .param("key", event.recipient())
        .param("payload", payload)
        .param("createdAt", Timestamp.from(event.occurredAt()))
        .update();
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
    jdbc.sql("UPDATE outbox SET published_at = :now WHERE event_id = :id")
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("""
            UPDATE outbox SET attempts = attempts + 1, last_error = :error WHERE event_id = :id
            """)
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, Instant now) {
    int inserted = jdbc.sql("""
            INSERT INTO consumer_inbox (event_id, processed_at)
            VALUES (:id, :now)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("now", Timestamp.from(now))
        .update();
    return inserted == 1;
  }

  @Override
  public void insertDeadLetter(UUID eventId, UUID notificationId, String reason, String payload, Instant now) {
    jdbc.sql("""
            INSERT INTO dead_letters (event_id, notification_id, reason, payload, created_at)
            VALUES (:id, :notificationId, :reason, :payload, :createdAt)
            """)
        .param("id", eventId)
        .param("notificationId", notificationId)
        .param("reason", reason)
        .param("payload", payload)
        .param("createdAt", Timestamp.from(now))
        .update();
  }

  @Override
  public Optional<DeadLetter> findDeadLetter(UUID eventId) {
    return jdbc.sql("""
            SELECT event_id, notification_id, reason, payload, replayed_at
            FROM dead_letters WHERE event_id = :id
            """)
        .param("id", eventId)
        .query(this::mapDeadLetter)
        .optional();
  }

  @Override
  public List<DeadLetter> listDeadLetters() {
    return jdbc.sql("""
            SELECT event_id, notification_id, reason, payload, replayed_at
            FROM dead_letters ORDER BY created_at, event_id
            """)
        .query(this::mapDeadLetter)
        .list();
  }

  @Override
  public void markDeadLetterReplayed(UUID eventId, Instant now) {
    jdbc.sql("UPDATE dead_letters SET replayed_at = :now WHERE event_id = :id")
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void insertAudit(UUID id, UUID notificationId, String actorId, String action, Instant now) {
    jdbc.sql("""
            INSERT INTO retry_audit (id, notification_id, actor_id, action, created_at)
            VALUES (:id, :notificationId, :actor, :action, :createdAt)
            """)
        .param("id", id)
        .param("notificationId", notificationId)
        .param("actor", actorId)
        .param("action", action)
        .param("createdAt", Timestamp.from(now))
        .update();
  }

  @Override
  public Map<String, Integer> countByStatus() {
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (NotificationStatus status : NotificationStatus.values()) {
      counts.put(status.name(), 0);
    }
    jdbc.sql("SELECT status, count(*) AS total FROM notifications GROUP BY status")
        .query((rs, row) -> {
          counts.put(rs.getString("status"), rs.getInt("total"));
          return null;
        })
        .list();
    return counts;
  }

  @Override
  public int unpublishedCount() {
    return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single();
  }

  @Override
  public int deadLetterCount() {
    return jdbc.sql("SELECT count(*) FROM dead_letters WHERE replayed_at IS NULL").query(Integer.class).single();
  }

  private String select() {
    return """
        SELECT id, owner_id, template_id, template_version, channel, recipient, payload_json, status, version,
               attempt_count, next_retry_at, last_error, correlation_id, created_at, updated_at
        FROM notifications
        """;
  }

  private Notification map(ResultSet rs, int row) throws SQLException {
    Channel channel = Channel.parse(rs.getString("channel"));
    return new Notification(
        rs.getObject("id", UUID.class),
        OwnerId.parse(rs.getString("owner_id")),
        rs.getString("template_id"),
        rs.getInt("template_version"),
        channel,
        Recipient.parse(channel, rs.getString("recipient")),
        new Payload(readMap(rs.getString("payload_json"))),
        NotificationStatus.valueOf(rs.getString("status")),
        rs.getLong("version"),
        rs.getInt("attempt_count"),
        instant(rs, "next_retry_at"),
        rs.getString("last_error"),
        rs.getString("correlation_id"),
        instant(rs, "created_at"),
        instant(rs, "updated_at"));
  }

  private DeadLetter mapDeadLetter(ResultSet rs, int row) throws SQLException {
    return new DeadLetter(
        rs.getObject("event_id", UUID.class),
        rs.getObject("notification_id", UUID.class),
        rs.getString("reason"),
        rs.getString("payload"),
        instant(rs, "replayed_at"));
  }

  private Map<String, String> readMap(String json) {
    try {
      return mapper.readValue(json, new TypeReference<Map<String, String>>() {});
    } catch (Exception ex) {
      throw new IllegalStateException("Payload JSON is invalid", ex);
    }
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON serialization failed", ex);
    }
  }

  private static Timestamp timestamp(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp timestamp = rs.getTimestamp(column);
    return timestamp == null ? null : timestamp.toInstant();
  }
}
