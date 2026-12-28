package io.github.systemsdesignchallenger.urlshortener.adapters.out.postgres;

import io.github.systemsdesignchallenger.urlshortener.application.LinkStore;
import io.github.systemsdesignchallenger.urlshortener.domain.DestinationUrl;
import io.github.systemsdesignchallenger.urlshortener.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.urlshortener.domain.KeysetCursor;
import io.github.systemsdesignchallenger.urlshortener.domain.Link;
import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import io.github.systemsdesignchallenger.urlshortener.domain.ShortCode;
import io.github.systemsdesignchallenger.urlshortener.domain.UrlShortenerException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcLinkStore implements LinkStore {
  private final JdbcClient jdbc;

  public JdbcLinkStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insert(Link link) {
    int inserted = jdbc.sql("""
            INSERT INTO links (code, owner_id, destination, status, version, created_at, updated_at, expires_at)
            VALUES (:code, :owner, :destination, :status, :version, :createdAt, :updatedAt, :expiresAt)
            ON CONFLICT (code) DO NOTHING
            """)
        .param("code", link.code().value())
        .param("owner", link.owner().value())
        .param("destination", link.destination().value())
        .param("status", link.status().name())
        .param("version", link.version())
        .param("createdAt", Timestamp.from(link.createdAt()))
        .param("updatedAt", Timestamp.from(link.updatedAt()))
        .param("expiresAt", link.expiresAt() == null ? null : Timestamp.from(link.expiresAt()))
        .update();
    if (inserted == 0) {
      throw new UrlShortenerException(UrlShortenerException.Kind.DUPLICATE_CODE, "Short code already exists");
    }
  }

  @Override
  public Optional<Link> findByCode(String code) {
    return jdbc.sql("""
            SELECT code, owner_id, destination, status, version, created_at, updated_at, expires_at
            FROM links WHERE code = :code
            """)
        .param("code", code)
        .query(this::map)
        .optional();
  }

  @Override
  public Optional<Link> findOwned(OwnerId owner, String code) {
    return findByCode(code).filter(link -> link.ownedBy(owner));
  }

  @Override
  public List<Link> listOwned(OwnerId owner, KeysetCursor after, int limit) {
    return jdbc.sql("""
            SELECT code, owner_id, destination, status, version, created_at, updated_at, expires_at
            FROM links
            WHERE owner_id = :owner
              AND (
                :hasCursor = FALSE
                OR created_at < :createdAt
                OR (created_at = :createdAt AND code < :code)
              )
            ORDER BY created_at DESC, code DESC
            LIMIT :limit
            """)
        .param("owner", owner.value())
        .param("hasCursor", after != null)
        .param("createdAt", after == null ? Timestamp.from(Instant.EPOCH) : Timestamp.from(after.createdAt()))
        .param("code", after == null ? "" : after.code())
        .param("limit", limit)
        .query(this::map)
        .list();
  }

  @Override
  public boolean updateIfVersion(Link updated, long expectedVersion) {
    int rows = jdbc.sql("""
            UPDATE links
            SET destination = :destination,
                expires_at = :expiresAt,
                version = :version,
                updated_at = :updatedAt
            WHERE code = :code
              AND owner_id = :owner
              AND version = :expected
              AND status = 'ACTIVE'
            """)
        .param("destination", updated.destination().value())
        .param("expiresAt", updated.expiresAt() == null ? null : Timestamp.from(updated.expiresAt()))
        .param("version", updated.version())
        .param("updatedAt", Timestamp.from(updated.updatedAt()))
        .param("code", updated.code().value())
        .param("owner", updated.owner().value())
        .param("expected", expectedVersion)
        .update();
    return rows == 1;
  }

  @Override
  public boolean retireIfActive(OwnerId owner, String code, Instant now) {
    int rows = jdbc.sql("""
            UPDATE links
            SET status = 'RETIRED', version = version + 1, updated_at = :updatedAt
            WHERE code = :code AND owner_id = :owner AND status = 'ACTIVE'
            """)
        .param("updatedAt", Timestamp.from(now))
        .param("code", code)
        .param("owner", owner.value())
        .update();
    return rows == 1;
  }

  @Override
  public void insertIdempotency(OwnerId owner, IdempotencyKey key, String fingerprint, String code, Instant now) {
    int inserted = jdbc.sql("""
            INSERT INTO creation_idempotency (owner_id, idempotency_key, request_hash, code, created_at)
            VALUES (:owner, :key, :hash, :code, :createdAt)
            ON CONFLICT (owner_id, idempotency_key) DO NOTHING
            """)
        .param("owner", owner.value())
        .param("key", key.value())
        .param("hash", fingerprint)
        .param("code", code)
        .param("createdAt", Timestamp.from(now))
        .update();
    if (inserted == 0) {
      throw new UrlShortenerException(
          UrlShortenerException.Kind.DUPLICATE_IDEMPOTENCY, "Idempotency key already exists");
    }
  }

  @Override
  public Optional<IdempotencyRecord> findIdempotency(OwnerId owner, IdempotencyKey key) {
    return jdbc.sql("""
            SELECT request_hash, code
            FROM creation_idempotency
            WHERE owner_id = :owner AND idempotency_key = :key
            """)
        .param("owner", owner.value())
        .param("key", key.value())
        .query((rs, row) -> new IdempotencyRecord(rs.getString("request_hash"), rs.getString("code")))
        .optional();
  }

  private Link map(ResultSet rs, int rowNum) throws SQLException {
    Instant expires = readInstant(rs, "expires_at");
    return new Link(
        OwnerId.parse(rs.getString("owner_id")),
        ShortCode.parse(rs.getString("code")),
        DestinationUrl.parse(rs.getString("destination")),
        LinkStatus.valueOf(rs.getString("status")),
        rs.getLong("version"),
        readInstant(rs, "created_at"),
        readInstant(rs, "updated_at"),
        expires);
  }

  private static Instant readInstant(ResultSet rs, String column) throws SQLException {
    OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }
}
