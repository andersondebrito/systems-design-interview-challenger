package io.github.systemsdesignchallenger.vectors.adapters.out.postgres;

import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore;
import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.vectors.domain.TenantId;
import io.github.systemsdesignchallenger.vectors.domain.VectorException;
import java.sql.Array;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcDocumentStore implements DocumentStore {
  private final JdbcClient jdbc;

  public JdbcDocumentStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void requireVectorExtension() {
    try {
      String version = jdbc.sql("SELECT extversion FROM pg_extension WHERE extname = 'vector'")
          .query(String.class)
          .optional()
          .orElse(null);
      if (version == null || version.isBlank()) {
        throw new VectorException(
            VectorException.Kind.UNAVAILABLE, "PostgreSQL pgvector extension is required and was not found");
      }
    } catch (DataAccessException ex) {
      throw new VectorException(
          VectorException.Kind.UNAVAILABLE, "PostgreSQL pgvector extension is required and is incompatible");
    }
  }

  @Override
  public void insertDocument(DocumentRecord document) {
    jdbc.sql("""
            INSERT INTO documents (
              tenant_id, id, source_id, version, owner_id, title, body, acl, deleted_at,
              embedding_model, embedding_version, embedding_dim, created_at, updated_at)
            VALUES (
              :tenant, :id, :source, :version, :owner, :title, :body, string_to_array(:acl, ','), NULL,
              :model, :embeddingVersion, :dim, :created, :updated)
            """)
        .param("tenant", document.tenantId().value())
        .param("id", document.id())
        .param("source", document.sourceId())
        .param("version", document.version())
        .param("owner", document.ownerId())
        .param("title", document.title())
        .param("body", document.body())
        .param("acl", String.join(",", document.acl()))
        .param("model", document.embeddingModel())
        .param("embeddingVersion", document.embeddingVersion())
        .param("dim", document.embeddingDim())
        .param("created", Timestamp.from(document.createdAt()))
        .param("updated", Timestamp.from(document.updatedAt()))
        .update();
  }

  @Override
  public void insertChunk(ChunkRecord chunk) {
    jdbc.sql("""
            INSERT INTO chunks (
              tenant_id, document_id, chunk_id, ordinal, body, source_id, version, embedding,
              embedding_model, embedding_version, embedding_dim, search_vector)
            VALUES (
              :tenant, :document, :chunk, :ordinal, :body, :source, :version, CAST(:embedding AS vector),
              :model, :embeddingVersion, :dim, to_tsvector('simple', :body))
            """)
        .param("tenant", chunk.tenantId().value())
        .param("document", chunk.documentId())
        .param("chunk", chunk.chunkId())
        .param("ordinal", chunk.ordinal())
        .param("body", chunk.body())
        .param("source", chunk.sourceId())
        .param("version", chunk.version())
        .param("embedding", chunk.embedding().toPgLiteral())
        .param("model", chunk.embeddingModel())
        .param("embeddingVersion", chunk.embeddingVersion())
        .param("dim", chunk.embeddingDim())
        .update();
  }

  @Override
  public Optional<DocumentRecord> findLive(TenantId tenantId, UUID documentId) {
    return jdbc.sql("""
            SELECT * FROM documents
            WHERE tenant_id = :tenant AND id = :id AND deleted_at IS NULL
            """)
        .param("tenant", tenantId.value())
        .param("id", documentId)
        .query(this::mapDocument)
        .optional();
  }

  @Override
  public Optional<DocumentRecord> findLiveBySource(TenantId tenantId, String sourceId) {
    return jdbc.sql("""
            SELECT * FROM documents
            WHERE tenant_id = :tenant AND source_id = :source AND deleted_at IS NULL
            """)
        .param("tenant", tenantId.value())
        .param("source", sourceId)
        .query(this::mapDocument)
        .optional();
  }

  @Override
  public void markDeleted(TenantId tenantId, UUID documentId, Instant deletedAt) {
    jdbc.sql("""
            UPDATE documents
            SET deleted_at = :deleted, updated_at = :deleted
            WHERE tenant_id = :tenant AND id = :id AND deleted_at IS NULL
            """)
        .param("deleted", Timestamp.from(deletedAt))
        .param("tenant", tenantId.value())
        .param("id", documentId)
        .update();
  }

  @Override
  public void replaceAcl(TenantId tenantId, UUID documentId, List<String> acl, long version, Instant updatedAt) {
    jdbc.sql("""
            UPDATE documents
            SET acl = string_to_array(:acl, ','), version = :version, updated_at = :updated
            WHERE tenant_id = :tenant AND id = :id AND deleted_at IS NULL
            """)
        .param("acl", String.join(",", acl))
        .param("version", version)
        .param("updated", Timestamp.from(updatedAt))
        .param("tenant", tenantId.value())
        .param("id", documentId)
        .update();
  }

  @Override
  public void deleteChunks(TenantId tenantId, UUID documentId) {
    jdbc.sql("DELETE FROM chunks WHERE tenant_id = :tenant AND document_id = :document")
        .param("tenant", tenantId.value())
        .param("document", documentId)
        .update();
  }

  @Override
  public List<RankedHit> exactSearch(
      TenantId tenantId,
      String principal,
      EmbeddingVector query,
      String model,
      String version,
      int dimension,
      int limit,
      boolean approximate,
      int efSearch) {
    if (approximate) {
      jdbc.sql("SET LOCAL hnsw.ef_search = " + efSearch).update();
      jdbc.sql("SET LOCAL hnsw.iterative_scan = relaxed_order").update();
    } else {
      jdbc.sql("SET LOCAL enable_indexscan = off").update();
      jdbc.sql("SET LOCAL enable_bitmapscan = off").update();
    }
    return jdbc.sql("""
            SELECT document_id, source_id, title, score
            FROM (
              SELECT d.id AS document_id, d.source_id, d.title,
                     MAX(1 - (c.embedding <=> CAST(:query AS vector))) AS score
              FROM chunks c
              JOIN documents d ON d.tenant_id = c.tenant_id AND d.id = c.document_id
              WHERE d.tenant_id = :tenant
                AND d.deleted_at IS NULL
                AND :principal = ANY (d.acl)
                AND c.embedding_model = :model
                AND c.embedding_version = :version
                AND c.embedding_dim = :dim
              GROUP BY d.id, d.source_id, d.title
            ) ranked
            ORDER BY score DESC, document_id ASC
            LIMIT :limit
            """)
        .param("query", query.toPgLiteral())
        .param("tenant", tenantId.value())
        .param("principal", principal)
        .param("model", model)
        .param("version", version)
        .param("dim", dimension)
        .param("limit", limit)
        .query((rs, row) -> new RankedHit(
            rs.getObject("document_id", UUID.class),
            rs.getString("source_id"),
            rs.getString("title"),
            rs.getDouble("score")))
        .list();
  }

  @Override
  public List<RankedHit> lexicalSearch(TenantId tenantId, String principal, String query, int limit) {
    return jdbc.sql("""
            SELECT document_id, source_id, title, score
            FROM (
              SELECT d.id AS document_id, d.source_id, d.title,
                     MAX(ts_rank(c.search_vector, plainto_tsquery('simple', :query))) AS score
              FROM chunks c
              JOIN documents d ON d.tenant_id = c.tenant_id AND d.id = c.document_id
              WHERE d.tenant_id = :tenant
                AND d.deleted_at IS NULL
                AND :principal = ANY (d.acl)
                AND c.search_vector @@ plainto_tsquery('simple', :query)
              GROUP BY d.id, d.source_id, d.title
            ) ranked
            ORDER BY score DESC, document_id ASC
            LIMIT :limit
            """)
        .param("query", query)
        .param("tenant", tenantId.value())
        .param("principal", principal)
        .param("limit", limit)
        .query((rs, row) -> new RankedHit(
            rs.getObject("document_id", UUID.class),
            rs.getString("source_id"),
            rs.getString("title"),
            rs.getDouble("score")))
        .list();
  }

  @Override
  public List<DocumentRecord> liveDocuments(int limit) {
    return jdbc.sql("""
            SELECT * FROM documents
            WHERE deleted_at IS NULL
            ORDER BY tenant_id, id
            LIMIT :limit
            """)
        .param("limit", limit)
        .query(this::mapDocument)
        .list();
  }

  @Override
  public void rebuildIndex() {
    jdbc.sql("REINDEX INDEX chunks_embedding_hnsw_idx").update();
  }

  @Override
  public Diagnostics diagnostics() {
    requireVectorExtension();
    int live = jdbc.sql("SELECT count(*) FROM documents WHERE deleted_at IS NULL").query(Integer.class).single();
    int chunks = jdbc.sql("SELECT count(*) FROM chunks").query(Integer.class).single();
    String version = jdbc.sql("SELECT extversion FROM pg_extension WHERE extname = 'vector'")
        .query(String.class)
        .single();
    return new Diagnostics(live, chunks, version);
  }

  private DocumentRecord mapDocument(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Array acl = rs.getArray("acl");
    String[] values = acl == null ? new String[0] : (String[]) acl.getArray();
    Timestamp deleted = rs.getTimestamp("deleted_at");
    return new DocumentRecord(
        TenantId.parse(rs.getString("tenant_id")),
        rs.getObject("id", UUID.class),
        rs.getString("source_id"),
        rs.getLong("version"),
        rs.getString("owner_id"),
        rs.getString("title"),
        rs.getString("body"),
        Arrays.asList(values),
        deleted == null ? null : deleted.toInstant(),
        rs.getString("embedding_model"),
        rs.getString("embedding_version"),
        rs.getInt("embedding_dim"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
