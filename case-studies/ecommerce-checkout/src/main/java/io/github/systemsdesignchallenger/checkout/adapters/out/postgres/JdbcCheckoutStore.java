package io.github.systemsdesignchallenger.checkout.adapters.out.postgres;

import io.github.systemsdesignchallenger.checkout.application.CatalogItem;
import io.github.systemsdesignchallenger.checkout.application.CheckoutLine;
import io.github.systemsdesignchallenger.checkout.application.CheckoutRecord;
import io.github.systemsdesignchallenger.checkout.application.CheckoutStore;
import io.github.systemsdesignchallenger.checkout.application.StoredResponse;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutEvent;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutStatus;
import io.github.systemsdesignchallenger.checkout.domain.Money;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import io.github.systemsdesignchallenger.checkout.domain.Quantity;
import io.github.systemsdesignchallenger.checkout.domain.SagaStep;
import io.github.systemsdesignchallenger.checkout.domain.Sku;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcCheckoutStore implements CheckoutStore {
  private final JdbcClient jdbc;

  public JdbcCheckoutStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<CatalogItem> findCatalog(Sku sku) {
    return jdbc.sql("""
            SELECT sku, title, unit_price_minor
            FROM checkout.catalog WHERE sku = :sku
            """)
        .param("sku", sku.value())
        .query((rs, row) -> new CatalogItem(
            Sku.parse(rs.getString("sku")),
            rs.getString("title"),
            Money.ofMinor(rs.getLong("unit_price_minor"))))
        .optional();
  }

  @Override
  public void insertCheckout(CheckoutRecord checkout) {
    jdbc.sql("""
            INSERT INTO checkout.checkouts
              (id, owner_id, status, currency, total_minor, version, created_at, updated_at, payment_deadline)
            VALUES
              (:id, :owner, :status, 'USD', :total, :version, :created, :updated, :deadline)
            """)
        .param("id", checkout.id())
        .param("owner", checkout.ownerId().value())
        .param("status", checkout.status().name())
        .param("total", checkout.total().minorUnits())
        .param("version", checkout.version())
        .param("created", Timestamp.from(checkout.createdAt()))
        .param("updated", Timestamp.from(checkout.updatedAt()))
        .param("deadline", checkout.paymentDeadline() == null ? null : Timestamp.from(checkout.paymentDeadline()))
        .update();
    for (CheckoutLine line : checkout.lines()) {
      jdbc.sql("""
              INSERT INTO checkout.checkout_lines
                (checkout_id, line_no, sku, quantity, unit_price_minor, line_total_minor)
              VALUES
                (:checkoutId, :lineNo, :sku, :quantity, :unit, :total)
              """)
          .param("checkoutId", checkout.id())
          .param("lineNo", line.lineNo())
          .param("sku", line.sku().value())
          .param("quantity", line.quantity().value())
          .param("unit", line.unitPrice().minorUnits())
          .param("total", line.lineTotal().minorUnits())
          .update();
    }
  }

  @Override
  public Optional<CheckoutRecord> findCheckout(UUID id) {
    return load(id, false);
  }

  @Override
  public Optional<CheckoutRecord> lockCheckout(UUID id) {
    return load(id, true);
  }

  @Override
  public boolean updateStatus(
      UUID id, CheckoutStatus from, CheckoutStatus to, Instant now, Instant paymentDeadline) {
    int updated = jdbc.sql("""
            UPDATE checkout.checkouts
            SET status = :to, version = version + 1, updated_at = :now, payment_deadline = :deadline
            WHERE id = :id AND status = :from
            """)
        .param("to", to.name())
        .param("now", Timestamp.from(now))
        .param("deadline", paymentDeadline == null ? null : Timestamp.from(paymentDeadline))
        .param("id", id)
        .param("from", from.name())
        .update();
    return updated == 1;
  }

  @Override
  public List<CheckoutRecord> claimActive(int batchSize) {
    List<UUID> ids = jdbc.sql("""
            SELECT id FROM checkout.checkouts
            WHERE status IN ('NEW', 'RESERVING', 'RESERVED', 'PAYMENT_PENDING', 'COMPENSATING')
            ORDER BY updated_at, id
            LIMIT :batch
            """)
        .param("batch", batchSize)
        .query(UUID.class)
        .list();
    return ids.stream().map(id -> findCheckout(id).orElseThrow()).toList();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM checkout.idempotency_records
            WHERE owner_id = :owner AND action = :action AND idempotency_key = :key
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(
            rs.getString("request_hash"),
            rs.getInt("response_status"),
            rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
            INSERT INTO checkout.idempotency_records
              (owner_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:owner, :action, :key, :hash, :status, :body, :now)
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public void upsertSagaStep(UUID checkoutId, SagaStep step, UUID stepId, String status, Instant now) {
    jdbc.sql("""
            INSERT INTO checkout.saga_steps (checkout_id, step_name, step_id, status, attempts, updated_at)
            VALUES (:checkoutId, :step, :stepId, :status, 1, :now)
            ON CONFLICT (checkout_id, step_name) DO UPDATE
            SET status = EXCLUDED.status,
                attempts = checkout.saga_steps.attempts + 1,
                updated_at = EXCLUDED.updated_at
            """)
        .param("checkoutId", checkoutId)
        .param("step", step.name())
        .param("stepId", stepId)
        .param("status", status)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertOutbox(CheckoutEvent event, String payload) {
    jdbc.sql("""
            INSERT INTO checkout.outbox
              (event_id, event_type, event_version, aggregate_id, partition_key, payload, created_at)
            VALUES
              (:id, :type, :version, :aggregate, :key, :payload, :created)
            """)
        .param("id", event.eventId())
        .param("type", event.eventType())
        .param("version", event.eventVersion())
        .param("aggregate", event.checkoutId())
        .param("key", event.checkoutId().toString())
        .param("payload", payload)
        .param("created", Timestamp.from(event.occurredAt()))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int batchSize) {
    return jdbc.sql("""
            SELECT event_id, partition_key, payload
            FROM checkout.outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """)
        .param("batch", batchSize)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class),
            rs.getString("partition_key"),
            rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("""
            UPDATE checkout.outbox
            SET published_at = :now, last_error = NULL
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("""
            UPDATE checkout.outbox
            SET attempts = attempts + 1, last_error = :error
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, Instant now) {
    int inserted = jdbc.sql("""
            INSERT INTO checkout.consumer_inbox (event_id, processed_at)
            VALUES (:id, :now)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("now", Timestamp.from(now))
        .update();
    return inserted == 1;
  }

  @Override
  public int unpublishedCount() {
    return jdbc.sql("SELECT count(*) FROM checkout.outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
  }

  private Optional<CheckoutRecord> load(UUID id, boolean lock) {
    String sql = """
        SELECT id, owner_id, status, total_minor, version, created_at, updated_at, payment_deadline
        FROM checkout.checkouts WHERE id = :id
        """ + (lock ? " FOR UPDATE" : "");
    Optional<CheckoutRecord> header = jdbc.sql(sql)
        .param("id", id)
        .query(this::mapHeader)
        .optional();
    if (header.isEmpty()) {
      return Optional.empty();
    }
    List<CheckoutLine> lines = jdbc.sql("""
            SELECT line_no, sku, quantity, unit_price_minor, line_total_minor
            FROM checkout.checkout_lines
            WHERE checkout_id = :id
            ORDER BY line_no
            """)
        .param("id", id)
        .query((rs, row) -> new CheckoutLine(
            rs.getInt("line_no"),
            Sku.parse(rs.getString("sku")),
            new Quantity(rs.getInt("quantity")),
            Money.ofMinor(rs.getLong("unit_price_minor")),
            Money.ofMinor(rs.getLong("line_total_minor"))))
        .list();
    CheckoutRecord base = header.get();
    return Optional.of(new CheckoutRecord(
        base.id(),
        base.ownerId(),
        base.status(),
        base.total(),
        base.version(),
        base.createdAt(),
        base.updatedAt(),
        base.paymentDeadline(),
        lines));
  }

  private CheckoutRecord mapHeader(ResultSet rs, int row) throws SQLException {
    Timestamp deadline = rs.getTimestamp("payment_deadline");
    return new CheckoutRecord(
        rs.getObject("id", UUID.class),
        OwnerId.parse(rs.getString("owner_id")),
        CheckoutStatus.valueOf(rs.getString("status")),
        Money.ofMinor(rs.getLong("total_minor")),
        rs.getLong("version"),
        instant(rs, "created_at"),
        instant(rs, "updated_at"),
        deadline == null ? null : deadline.toInstant(),
        List.of());
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    return rs.getTimestamp(column).toInstant();
  }
}
