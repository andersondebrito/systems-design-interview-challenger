package io.github.systemsdesignchallenger.video.adapters.out.postgres;

import io.github.systemsdesignchallenger.video.application.AssetRecord;
import io.github.systemsdesignchallenger.video.application.AssetStore;
import io.github.systemsdesignchallenger.video.application.IdempotencyHit;
import io.github.systemsdesignchallenger.video.application.OutboxEvent;
import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.OwnerId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcAssetStore implements AssetStore {
  private final JdbcClient jdbc;

  public JdbcAssetStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insert(AssetRecord asset) {
    jdbc.sql("""
            INSERT INTO assets (
              id, owner_id, title, content_type, declared_size_bytes, object_key, manifest_key,
              status, version, attempt_count, last_error, upload_expires_at, created_at, updated_at)
            VALUES (
              :id, :owner, :title, :type, :size, :objectKey, :manifestKey,
              :status, :version, :attempts, :error, :uploadExpires, :created, :updated)
            """)
        .param("id", asset.id())
        .param("owner", asset.ownerId().value())
        .param("title", asset.title())
        .param("type", asset.contentType())
        .param("size", asset.declaredSizeBytes())
        .param("objectKey", asset.objectKey().value())
        .param("manifestKey", asset.manifestKey() == null ? null : asset.manifestKey().value())
        .param("status", asset.status().name())
        .param("version", asset.version())
        .param("attempts", asset.attemptCount())
        .param("error", asset.lastError())
        .param("uploadExpires", Timestamp.from(asset.uploadExpiresAt()))
        .param("created", Timestamp.from(asset.createdAt()))
        .param("updated", Timestamp.from(asset.updatedAt()))
        .update();
  }

  @Override
  public Optional<AssetRecord> find(UUID id) {
    return jdbc.sql("SELECT * FROM assets WHERE id = :id")
        .param("id", id)
        .query(this::map)
        .optional();
  }

  @Override
  public Optional<AssetRecord> lock(UUID id) {
    return jdbc.sql("SELECT * FROM assets WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(this::map)
        .optional();
  }

  @Override
  public void update(AssetRecord asset) {
    jdbc.sql("""
            UPDATE assets
            SET manifest_key = :manifestKey,
                status = :status,
                version = :version,
                attempt_count = :attempts,
                last_error = :error,
                updated_at = :updated,
                deleted_at = CASE WHEN :status = 'DELETED' THEN :updated ELSE deleted_at END
            WHERE id = :id
            """)
        .param("manifestKey", asset.manifestKey() == null ? null : asset.manifestKey().value())
        .param("status", asset.status().name())
        .param("version", asset.version())
        .param("attempts", asset.attemptCount())
        .param("error", asset.lastError())
        .param("updated", Timestamp.from(asset.updatedAt()))
        .param("id", asset.id())
        .update();
  }

  @Override
  public Optional<IdempotencyHit> findIdempotency(OwnerId owner, String key) {
    return jdbc.sql("""
            SELECT request_hash, asset_id FROM asset_idempotency
            WHERE owner_id = :owner AND idempotency_key = :key
            """)
        .param("owner", owner.value())
        .param("key", key)
        .query((rs, row) -> new IdempotencyHit(rs.getString("request_hash"), rs.getObject("asset_id", UUID.class)))
        .optional();
  }

  @Override
  public void insertIdempotency(OwnerId owner, String key, String hash, UUID assetId, Instant now) {
    jdbc.sql("""
            INSERT INTO asset_idempotency (owner_id, idempotency_key, request_hash, asset_id, created_at)
            VALUES (:owner, :key, :hash, :assetId, :created)
            """)
        .param("owner", owner.value())
        .param("key", key)
        .param("hash", hash)
        .param("assetId", assetId)
        .param("created", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertOutbox(OutboxEvent event) {
    jdbc.sql("""
            INSERT INTO outbox (event_id, asset_id, event_type, event_version, payload_json, created_at)
            VALUES (:id, :assetId, :type, :version, :payload, :created)
            """)
        .param("id", event.eventId())
        .param("assetId", event.assetId())
        .param("type", event.eventType())
        .param("version", event.eventVersion())
        .param("payload", event.payloadJson())
        .param("created", Timestamp.from(event.createdAt()))
        .update();
  }

  @Override
  public List<OutboxEvent> unpublished(int limit) {
    return jdbc.sql("""
            SELECT event_id, asset_id, event_type, event_version, payload_json, created_at
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :limit
            """)
        .param("limit", limit)
        .query((rs, row) -> new OutboxEvent(
            rs.getObject("event_id", UUID.class),
            rs.getObject("asset_id", UUID.class),
            rs.getString("event_type"),
            rs.getInt("event_version"),
            rs.getString("payload_json"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("UPDATE outbox SET published_at = :now WHERE event_id = :id AND published_at IS NULL")
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean alreadyProcessed(UUID assetId, long version) {
    Integer count = jdbc.sql("""
            SELECT COUNT(*) FROM processed_jobs WHERE asset_id = :assetId AND job_version = :version
            """)
        .param("assetId", assetId)
        .param("version", version)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public void markProcessed(UUID assetId, long version, Instant now) {
    jdbc.sql("""
            INSERT INTO processed_jobs (asset_id, job_version, processed_at)
            VALUES (:assetId, :version, :now)
            ON CONFLICT DO NOTHING
            """)
        .param("assetId", assetId)
        .param("version", version)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public int unpublishedCount() {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  @Override
  public int countByStatus(AssetStatus status) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM assets WHERE status = :status")
        .param("status", status.name())
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  @Override
  public ObjectKey manifestKey(AssetRecord asset) {
    return ObjectKey.manifest(asset.ownerId(), asset.id());
  }

  private AssetRecord map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    String manifest = rs.getString("manifest_key");
    return new AssetRecord(
        rs.getObject("id", UUID.class),
        OwnerId.parse(rs.getString("owner_id")),
        rs.getString("title"),
        rs.getString("content_type"),
        rs.getInt("declared_size_bytes"),
        new ObjectKey(rs.getString("object_key")),
        manifest == null ? null : new ObjectKey(manifest),
        AssetStatus.valueOf(rs.getString("status")),
        rs.getLong("version"),
        rs.getInt("attempt_count"),
        rs.getString("last_error"),
        rs.getTimestamp("upload_expires_at").toInstant(),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
