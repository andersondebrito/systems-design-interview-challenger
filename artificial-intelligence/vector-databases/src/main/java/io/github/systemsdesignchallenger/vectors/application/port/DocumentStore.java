package io.github.systemsdesignchallenger.vectors.application.port;

import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.vectors.domain.TenantId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentStore {
  void requireVectorExtension();

  void insertDocument(DocumentRecord document);

  void insertChunk(ChunkRecord chunk);

  Optional<DocumentRecord> findLive(TenantId tenantId, UUID documentId);

  Optional<DocumentRecord> findLiveBySource(TenantId tenantId, String sourceId);

  void markDeleted(TenantId tenantId, UUID documentId, Instant deletedAt);

  void replaceAcl(TenantId tenantId, UUID documentId, List<String> acl, long version, Instant updatedAt);

  void deleteChunks(TenantId tenantId, UUID documentId);

  List<RankedHit> exactSearch(
      TenantId tenantId,
      String principal,
      EmbeddingVector query,
      String model,
      String version,
      int dimension,
      int limit,
      boolean approximate,
      int efSearch);

  List<RankedHit> lexicalSearch(TenantId tenantId, String principal, String query, int limit);

  List<DocumentRecord> liveDocuments(int limit);

  void rebuildIndex();

  Diagnostics diagnostics();

  record DocumentRecord(
      TenantId tenantId,
      UUID id,
      String sourceId,
      long version,
      String ownerId,
      String title,
      String body,
      List<String> acl,
      Instant deletedAt,
      String embeddingModel,
      String embeddingVersion,
      int embeddingDim,
      Instant createdAt,
      Instant updatedAt) {}

  record ChunkRecord(
      TenantId tenantId,
      UUID documentId,
      UUID chunkId,
      int ordinal,
      String body,
      String sourceId,
      long version,
      EmbeddingVector embedding,
      String embeddingModel,
      String embeddingVersion,
      int embeddingDim) {}

  record RankedHit(UUID documentId, String sourceId, String title, double score) {}

  record Diagnostics(int liveDocuments, int chunks, String extensionVersion) {}
}
