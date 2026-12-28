package io.github.systemsdesignchallenger.search.adapters.out.postgres;

import io.github.systemsdesignchallenger.search.application.Account;
import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.domain.ProductEvent;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcCatalogStore implements CatalogStore {
  private final JdbcClient jdbc;

  public JdbcCatalogStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Account> findAccount(String username) {
    return jdbc.sql("SELECT username, tenant_id, role FROM accounts WHERE username = :username")
        .param("username", username)
        .query((rs, row) -> new Account(rs.getString("username"), rs.getString("tenant_id"), rs.getString("role")))
        .optional();
  }

  @Override
  public Optional<StoredProduct> findProduct(UUID id) {
    return jdbc.sql("SELECT * FROM products WHERE id = :id").param("id", id).query(this::mapProduct).optional();
  }

  @Override
  public Optional<StoredProduct> findBySku(String tenantId, String sku) {
    return jdbc.sql("SELECT * FROM products WHERE tenant_id = :tenant AND sku = :sku AND deleted_at IS NULL")
        .param("tenant", tenantId)
        .param("sku", sku)
        .query(this::mapProduct)
        .optional();
  }

  @Override
  public Optional<IdempotencyRecord> findIdempotency(String tenantId, String key) {
    return jdbc.sql("""
        SELECT product_id, request_hash FROM product_idempotency
        WHERE tenant_id = :tenant AND idempotency_key = :key
        """)
        .param("tenant", tenantId)
        .param("key", key)
        .query((rs, row) -> new IdempotencyRecord(rs.getObject("product_id", UUID.class), rs.getString("request_hash")))
        .optional();
  }

  @Override
  public void insertProduct(StoredProduct product) {
    jdbc.sql("""
        INSERT INTO products (
          id, tenant_id, sku, name, description, category, price_cents, visibility,
          version, deleted_at, created_at, updated_at)
        VALUES (
          :id, :tenant, :sku, :name, :description, :category, :price, :visibility,
          :version, :deleted, :created, :updated)
        """)
        .param("id", product.id())
        .param("tenant", product.tenantId())
        .param("sku", product.sku())
        .param("name", product.name())
        .param("description", product.description())
        .param("category", product.category())
        .param("price", product.priceCents())
        .param("visibility", product.visibility())
        .param("version", product.version())
        .param("deleted", ts(product.deletedAt()))
        .param("created", ts(product.createdAt()))
        .param("updated", ts(product.updatedAt()))
        .update();
  }

  @Override
  public void updateProduct(StoredProduct product) {
    jdbc.sql("""
        UPDATE products SET
          name = :name, description = :description, category = :category, price_cents = :price,
          visibility = :visibility, version = :version, deleted_at = :deleted, updated_at = :updated
        WHERE id = :id
        """)
        .param("name", product.name())
        .param("description", product.description())
        .param("category", product.category())
        .param("price", product.priceCents())
        .param("visibility", product.visibility())
        .param("version", product.version())
        .param("deleted", ts(product.deletedAt()))
        .param("updated", ts(product.updatedAt()))
        .param("id", product.id())
        .update();
  }

  @Override
  public void insertIdempotency(String tenantId, String key, UUID productId, String hash) {
    jdbc.sql("""
        INSERT INTO product_idempotency (tenant_id, idempotency_key, product_id, request_hash)
        VALUES (:tenant, :key, :product, :hash)
        """)
        .param("tenant", tenantId)
        .param("key", key)
        .param("product", productId)
        .param("hash", hash)
        .update();
  }

  @Override
  public void insertOutbox(ProductEvent event, String payload) {
    jdbc.sql("""
        INSERT INTO outbox (event_id, product_id, partition_key, payload, created_at)
        VALUES (:id, :product, :key, :payload, :created)
        """)
        .param("id", event.eventId())
        .param("product", event.productId())
        .param("key", event.productId().toString())
        .param("payload", payload)
        .param("created", ts(event.occurredAt()))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int limit) {
    return jdbc.sql("""
        SELECT event_id, partition_key, payload FROM outbox
        WHERE published_at IS NULL
        ORDER BY created_at, event_id
        FOR UPDATE SKIP LOCKED
        LIMIT :limit
        """)
        .param("limit", limit)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class), rs.getString("partition_key"), rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant publishedAt) {
    jdbc.sql("UPDATE outbox SET published_at = :now WHERE event_id = :id")
        .param("now", ts(publishedAt))
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean inboxContains(UUID eventId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox WHERE event_id = :id")
        .param("id", eventId)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public void insertInbox(UUID eventId, Instant processedAt) {
    jdbc.sql("""
        INSERT INTO consumer_inbox (event_id, processed_at)
        VALUES (:id, :now)
        ON CONFLICT DO NOTHING
        """)
        .param("id", eventId)
        .param("now", ts(processedAt))
        .update();
  }

  @Override
  public Optional<ProjectionRow> findProjection(UUID productId) {
    return jdbc.sql("SELECT applied_version, tombstone FROM projection_state WHERE product_id = :id")
        .param("id", productId)
        .query((rs, row) -> new ProjectionRow(rs.getLong("applied_version"), rs.getBoolean("tombstone")))
        .optional();
  }

  @Override
  public void upsertProjection(UUID productId, long version, boolean tombstone, Instant updatedAt) {
    jdbc.sql("""
        INSERT INTO projection_state (product_id, applied_version, tombstone, updated_at)
        VALUES (:id, :version, :tombstone, :updated)
        ON CONFLICT (product_id) DO UPDATE SET
          applied_version = EXCLUDED.applied_version,
          tombstone = EXCLUDED.tombstone,
          updated_at = EXCLUDED.updated_at
        """)
        .param("id", productId)
        .param("version", version)
        .param("tombstone", tombstone)
        .param("updated", ts(updatedAt))
        .update();
  }

  @Override
  public List<StoredProduct> listLiveProducts() {
    return jdbc.sql("SELECT * FROM products WHERE deleted_at IS NULL ORDER BY updated_at, id")
        .query(this::mapProduct)
        .list();
  }

  @Override
  public long maxCatalogVersion() {
    Long value = jdbc.sql("SELECT COALESCE(MAX(version), 0) FROM products").query(Long.class).single();
    return value == null ? 0 : value;
  }

  @Override
  public long maxIndexedVersion() {
    Long value = jdbc.sql("SELECT COALESCE(MAX(applied_version), 0) FROM projection_state").query(Long.class).single();
    return value == null ? 0 : value;
  }

  @Override
  public int unpublishedCount() {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single();
    return count == null ? 0 : count;
  }

  @Override
  public void insertDeadLetter(
      UUID eventId, UUID productId, String reason, String payload, int attempts, Instant createdAt) {
    jdbc.sql("""
        INSERT INTO dead_letters (event_id, product_id, reason, payload, attempts, created_at)
        VALUES (:id, :product, :reason, :payload, :attempts, :created)
        ON CONFLICT DO NOTHING
        """)
        .param("id", eventId)
        .param("product", productId)
        .param("reason", reason)
        .param("payload", payload)
        .param("attempts", attempts)
        .param("created", ts(createdAt))
        .update();
  }

  @Override
  public List<DeadLetter> listDeadLetters() {
    return jdbc.sql("""
        SELECT event_id, product_id, reason, payload, attempts
        FROM dead_letters WHERE replayed_at IS NULL
        ORDER BY created_at, event_id
        """)
        .query(this::mapDeadLetter)
        .list();
  }

  @Override
  public Optional<DeadLetter> findDeadLetter(UUID eventId) {
    return jdbc.sql("""
        SELECT event_id, product_id, reason, payload, attempts
        FROM dead_letters WHERE event_id = :id
        """)
        .param("id", eventId)
        .query(this::mapDeadLetter)
        .optional();
  }

  @Override
  public void markDeadLetterReplayed(UUID eventId, Instant replayedAt) {
    jdbc.sql("UPDATE dead_letters SET replayed_at = :now WHERE event_id = :id")
        .param("now", ts(replayedAt))
        .param("id", eventId)
        .update();
  }

  @Override
  public void insertReindexRun(UUID id, String alias, String targetIndex, Instant watermark, Instant createdAt) {
    jdbc.sql("""
        INSERT INTO reindex_runs (id, source_alias, target_index, status, watermark, created_at)
        VALUES (:id, :alias, :target, 'RUNNING', :watermark, :created)
        """)
        .param("id", id)
        .param("alias", alias)
        .param("target", targetIndex)
        .param("watermark", ts(watermark))
        .param("created", ts(createdAt))
        .update();
  }

  @Override
  public void finishReindexRun(UUID id, String status, Instant finishedAt) {
    jdbc.sql("UPDATE reindex_runs SET status = :status, finished_at = :finished WHERE id = :id")
        .param("status", status)
        .param("finished", ts(finishedAt))
        .param("id", id)
        .update();
  }

  private StoredProduct mapProduct(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Timestamp deleted = rs.getTimestamp("deleted_at");
    return new StoredProduct(
        rs.getObject("id", UUID.class),
        rs.getString("tenant_id"),
        rs.getString("sku"),
        rs.getString("name"),
        rs.getString("description"),
        rs.getString("category"),
        rs.getInt("price_cents"),
        rs.getString("visibility"),
        rs.getLong("version"),
        deleted == null ? null : deleted.toInstant(),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }

  private DeadLetter mapDeadLetter(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new DeadLetter(
        rs.getObject("event_id", UUID.class),
        rs.getObject("product_id", UUID.class),
        rs.getString("reason"),
        rs.getString("payload"),
        rs.getInt("attempts"));
  }

  private static Timestamp ts(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }
}
