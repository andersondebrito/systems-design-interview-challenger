package io.github.systemsdesignchallenger.payment.adapters.out.postgres;

import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.domain.PaymentStatus;
import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcPaymentStore implements PaymentStore {
  private final JdbcClient jdbc;

  public JdbcPaymentStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insertPayment(PaymentRow row) {
    jdbc.sql("""
            INSERT INTO payments
              (id, owner_id, status, currency, amount_minor, captured_minor, refunded_minor,
               version, reconcile_attempts, manual_review, created_at, updated_at)
            VALUES
              (:id, :owner, :status, :currency, :amount, :captured, :refunded,
               :version, :attempts, :review, :created, :updated)
            """)
        .param("id", row.id())
        .param("owner", row.ownerId())
        .param("status", row.status().name())
        .param("currency", row.currency())
        .param("amount", row.amountMinor())
        .param("captured", row.capturedMinor())
        .param("refunded", row.refundedMinor())
        .param("version", row.version())
        .param("attempts", row.reconcileAttempts())
        .param("review", row.manualReview())
        .param("created", Timestamp.from(row.createdAt()))
        .param("updated", Timestamp.from(row.updatedAt()))
        .update();
  }

  @Override
  public Optional<PaymentRow> find(UUID id) {
    return load(id, false);
  }

  @Override
  public Optional<PaymentRow> lock(UUID id) {
    return load(id, true);
  }

  @Override
  public boolean updatePayment(PaymentRow row, long expectedVersion) {
    int updated = jdbc.sql("""
            UPDATE payments
            SET status = :status,
                captured_minor = :captured,
                refunded_minor = :refunded,
                version = :version,
                reconcile_attempts = :attempts,
                manual_review = :review,
                updated_at = :updated
            WHERE id = :id AND version = :expected
            """)
        .param("status", row.status().name())
        .param("captured", row.capturedMinor())
        .param("refunded", row.refundedMinor())
        .param("version", row.version())
        .param("attempts", row.reconcileAttempts())
        .param("review", row.manualReview())
        .param("updated", Timestamp.from(row.updatedAt()))
        .param("id", row.id())
        .param("expected", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public void insertAttempt(
      UUID id, UUID paymentId, String action, String providerKey, long amountMinor, ProviderOutcome outcome, Instant at) {
    jdbc.sql("""
            INSERT INTO payment_attempts
              (id, payment_id, action, provider_key, amount_minor, outcome, created_at)
            VALUES
              (:id, :paymentId, :action, :key, :amount, :outcome, :at)
            ON CONFLICT (provider_key) DO NOTHING
            """)
        .param("id", id)
        .param("paymentId", paymentId)
        .param("action", action)
        .param("key", providerKey)
        .param("amount", amountMinor)
        .param("outcome", outcome.name())
        .param("at", Timestamp.from(at))
        .update();
  }

  @Override
  public Optional<AttemptRow> latestAttempt(UUID paymentId) {
    return jdbc.sql("""
            SELECT payment_id, action, provider_key, amount_minor, outcome
            FROM payment_attempts
            WHERE payment_id = :id
            ORDER BY created_at DESC, id DESC
            LIMIT 1
            """)
        .param("id", paymentId)
        .query((rs, row) -> new AttemptRow(
            rs.getObject("payment_id", UUID.class),
            rs.getString("action"),
            rs.getString("provider_key"),
            rs.getLong("amount_minor"),
            ProviderOutcome.valueOf(rs.getString("outcome"))))
        .optional();
  }

  @Override
  public int refundAttemptCount(UUID paymentId) {
    return jdbc.sql("SELECT count(*) FROM payment_attempts WHERE payment_id = :id AND action = 'REFUND'")
        .param("id", paymentId)
        .query(Integer.class)
        .single();
  }

  @Override
  public Optional<IdempotencyRow> findIdempotency(String ownerId, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE owner_id = :owner AND action = :action AND idempotency_key = :key
            """)
        .param("owner", ownerId)
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new IdempotencyRow(
            rs.getString("request_hash"),
            rs.getInt("response_status"),
            rs.getString("response_body")))
        .optional();
  }

  @Override
  public void insertIdempotency(
      String ownerId, String action, String key, String hash, int status, String body, Instant at) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (owner_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:owner, :action, :key, :hash, :status, :body, :at)
            ON CONFLICT (owner_id, action, idempotency_key) DO NOTHING
            """)
        .param("owner", ownerId)
        .param("action", action)
        .param("key", key)
        .param("hash", hash)
        .param("status", status)
        .param("body", body)
        .param("at", Timestamp.from(at))
        .update();
  }

  @Override
  public void insertOutbox(OutboxRow row, Instant at) {
    jdbc.sql("""
            INSERT INTO outbox
              (event_id, event_type, event_version, aggregate_id, partition_key, payload, created_at)
            VALUES
              (:id, :type, :version, :aggregate, :key, :payload, :created)
            """)
        .param("id", row.eventId())
        .param("type", row.eventType())
        .param("version", row.eventVersion())
        .param("aggregate", row.aggregateId())
        .param("key", row.partitionKey())
        .param("payload", row.payload())
        .param("created", Timestamp.from(at))
        .update();
  }

  @Override
  public List<OutboxRow> claimUnpublished(int limit) {
    return jdbc.sql("""
            SELECT event_id, event_type, event_version, aggregate_id, partition_key, payload
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """)
        .param("batch", limit)
        .query((rs, row) -> new OutboxRow(
            rs.getObject("event_id", UUID.class),
            rs.getString("event_type"),
            rs.getInt("event_version"),
            rs.getObject("aggregate_id", UUID.class),
            rs.getString("partition_key"),
            rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant at) {
    jdbc.sql("""
            UPDATE outbox
            SET published_at = :now, last_error = NULL
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("now", Timestamp.from(at))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("""
            UPDATE outbox
            SET attempts = attempts + 1, last_error = :error
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, Instant at) {
    int inserted = jdbc.sql("""
            INSERT INTO consumer_inbox (event_id, processed_at)
            VALUES (:id, :now)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("now", Timestamp.from(at))
        .update();
    return inserted == 1;
  }

  @Override
  public boolean webhookSeen(UUID callbackId) {
    return jdbc.sql("SELECT count(*) FROM webhook_receipts WHERE callback_id = :id")
        .param("id", callbackId)
        .query(Integer.class)
        .single() > 0;
  }

  @Override
  public void insertWebhook(UUID callbackId, UUID paymentId, Instant at) {
    jdbc.sql("""
            INSERT INTO webhook_receipts (callback_id, payment_id, received_at)
            VALUES (:id, :paymentId, :at)
            ON CONFLICT (callback_id) DO NOTHING
            """)
        .param("id", callbackId)
        .param("paymentId", paymentId)
        .param("at", Timestamp.from(at))
        .update();
  }

  @Override
  public List<ReconciliationRow> reconciliationReport() {
    return jdbc.sql("""
            SELECT id, status, reconcile_attempts, manual_review, captured_minor, refunded_minor
            FROM payments
            ORDER BY updated_at, id
            """)
        .query((rs, row) -> new ReconciliationRow(
            rs.getObject("id", UUID.class),
            PaymentStatus.valueOf(rs.getString("status")),
            rs.getInt("reconcile_attempts"),
            rs.getBoolean("manual_review"),
            rs.getLong("captured_minor"),
            rs.getLong("refunded_minor")))
        .list();
  }

  @Override
  public List<PaymentRow> listUnknown() {
    return jdbc.sql("""
            SELECT id, owner_id, status, currency, amount_minor, captured_minor, refunded_minor,
                   version, reconcile_attempts, manual_review, created_at, updated_at
            FROM payments
            WHERE status = 'UNKNOWN'
            ORDER BY updated_at, id
            """)
        .query(this::mapPayment)
        .list();
  }

  @Override
  public int unpublishedCount() {
    return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single();
  }

  @Override
  public int unknownCount() {
    return jdbc.sql("SELECT count(*) FROM payments WHERE status = 'UNKNOWN'").query(Integer.class).single();
  }

  @Override
  public int paymentCount() {
    return jdbc.sql("SELECT count(*) FROM payments").query(Integer.class).single();
  }

  @Override
  public int inboxCount() {
    return jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single();
  }

  private Optional<PaymentRow> load(UUID id, boolean lock) {
    String sql = """
        SELECT id, owner_id, status, currency, amount_minor, captured_minor, refunded_minor,
               version, reconcile_attempts, manual_review, created_at, updated_at
        FROM payments WHERE id = :id
        """ + (lock ? " FOR UPDATE" : "");
    return jdbc.sql(sql).param("id", id).query(this::mapPayment).optional();
  }

  private PaymentRow mapPayment(ResultSet rs, int row) throws SQLException {
    return new PaymentRow(
        rs.getObject("id", UUID.class),
        rs.getString("owner_id"),
        PaymentStatus.valueOf(rs.getString("status")),
        rs.getString("currency"),
        rs.getLong("amount_minor"),
        rs.getLong("captured_minor"),
        rs.getLong("refunded_minor"),
        rs.getLong("version"),
        rs.getInt("reconcile_attempts"),
        rs.getBoolean("manual_review"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
