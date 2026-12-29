package io.github.systemsdesignchallenger.rag.application.port;

import io.github.systemsdesignchallenger.rag.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.rag.domain.TenantId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgeStore {
  void requireVectorExtension();

  void insertDocument(DocumentRecord document);

  void insertChunk(ChunkRecord chunk);

  Optional<DocumentRecord> findLive(TenantId tenantId, UUID documentId);

  Optional<DocumentRecord> findLiveBySource(TenantId tenantId, String sourceId);

  void markDeleted(TenantId tenantId, UUID documentId, Instant deletedAt);

  void replaceAcl(TenantId tenantId, UUID documentId, List<String> acl, long version, Instant updatedAt);

  List<RetrievedChunk> exactRetrieve(
      TenantId tenantId,
      String principal,
      EmbeddingVector query,
      String model,
      String version,
      int dimension,
      int limit);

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
      String location,
      EmbeddingVector embedding,
      String embeddingModel,
      String embeddingVersion,
      int embeddingDim) {}

  record RetrievedChunk(
      UUID chunkId,
      UUID documentId,
      String sourceId,
      String location,
      String body,
      double score) {}

  record Diagnostics(int liveDocuments, int chunks, String extensionVersion) {}
}
