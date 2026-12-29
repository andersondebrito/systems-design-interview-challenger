package io.github.systemsdesignchallenger.vectors.application;

import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore;
import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore.ChunkRecord;
import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore.DocumentRecord;
import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore.RankedHit;
import io.github.systemsdesignchallenger.vectors.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.vectors.config.AppProperties;
import io.github.systemsdesignchallenger.vectors.domain.AccessRules;
import io.github.systemsdesignchallenger.vectors.domain.ActorId;
import io.github.systemsdesignchallenger.vectors.domain.DocumentChunking;
import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.vectors.domain.ReciprocalRankFusion;
import io.github.systemsdesignchallenger.vectors.domain.RetrievalBounds;
import io.github.systemsdesignchallenger.vectors.domain.TenantId;
import io.github.systemsdesignchallenger.vectors.domain.VectorException;
import io.github.systemsdesignchallenger.vectors.domain.VectorMath;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DocumentService {
  private final DocumentStore store;
  private final UnitOfWork unitOfWork;
  private final EmbeddingProvider embeddings;
  private final Clock clock;
  private final VectorMetrics metrics;
  private final AppProperties properties;

  public DocumentService(
      DocumentStore store,
      UnitOfWork unitOfWork,
      EmbeddingProvider embeddings,
      Clock clock,
      VectorMetrics metrics,
      AppProperties properties) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.embeddings = embeddings;
    this.clock = clock;
    this.metrics = metrics;
    this.properties = properties;
  }

  public VectorView.DocumentView create(
      TenantId tenantId,
      ActorId actor,
      String role,
      String sourceId,
      String title,
      String body,
      List<String> acl,
      float[] vector,
      String model,
      String version) {
    AccessRules.requireWrite(role);
    String boundedSource = RetrievalBounds.requireSourceId(sourceId);
    String boundedTitle = RetrievalBounds.requireText(title, 80);
    String boundedBody = RetrievalBounds.requireText(body, 2000);
    List<String> boundedAcl = RetrievalBounds.requireAcl(acl);
    EmbeddingVector embedding = resolveVector(vector, boundedBody, model, version);
    Instant now = clock.instant();
    UUID documentId = UUID.randomUUID();
    try {
      return unitOfWork.call(() -> {
        if (store.findLiveBySource(tenantId, boundedSource).isPresent()) {
          throw new VectorException(VectorException.Kind.CONFLICT, "Live source id already exists");
        }
        DocumentRecord document = new DocumentRecord(
            tenantId,
            documentId,
            boundedSource,
            1,
            actor.value(),
            boundedTitle,
            boundedBody,
            boundedAcl,
            null,
            embeddings.model(),
            embeddings.version(),
            embeddings.dimension(),
            now,
            now);
        store.insertDocument(document);
        List<String> chunks = DocumentChunking.split(boundedBody);
        for (int i = 0; i < chunks.size(); i++) {
          EmbeddingVector chunkVector = vector == null ? embeddings.embed(chunks.get(i)) : embedding;
          store.insertChunk(new ChunkRecord(
              tenantId,
              documentId,
              UUID.randomUUID(),
              i,
              chunks.get(i),
              boundedSource,
              1,
              chunkVector,
              embeddings.model(),
              embeddings.version(),
              embeddings.dimension()));
        }
        metrics.record("create", "ok");
        return toView(document);
      });
    } catch (VectorException ex) {
      metrics.record("create", ex.kind().name().toLowerCase());
      throw ex;
    }
  }

  public void delete(TenantId tenantId, ActorId actor, String role, UUID documentId) {
    unitOfWork.call(() -> {
      DocumentRecord document = store.findLive(tenantId, documentId)
          .orElseThrow(() -> new VectorException(VectorException.Kind.NOT_FOUND, "Document was not found"));
      if (!AccessRules.canDelete(role, actor.value(), document.ownerId())) {
        throw new VectorException(VectorException.Kind.FORBIDDEN, "Delete is not allowed");
      }
      store.markDeleted(tenantId, documentId, clock.instant());
      metrics.record("delete", "ok");
      return null;
    });
  }

  public VectorView.DocumentView replaceAcl(
      TenantId tenantId, ActorId actor, String role, UUID documentId, List<String> acl) {
    AccessRules.requireWrite(role);
    List<String> boundedAcl = RetrievalBounds.requireAcl(acl);
    return unitOfWork.call(() -> {
      DocumentRecord document = store.findLive(tenantId, documentId)
          .orElseThrow(() -> new VectorException(VectorException.Kind.NOT_FOUND, "Document was not found"));
      if (!AccessRules.canDelete(role, actor.value(), document.ownerId())) {
        throw new VectorException(VectorException.Kind.FORBIDDEN, "ACL update is not allowed");
      }
      Instant now = clock.instant();
      store.replaceAcl(tenantId, documentId, boundedAcl, document.version() + 1, now);
      metrics.record("acl", "ok");
      return toView(new DocumentRecord(
          document.tenantId(),
          document.id(),
          document.sourceId(),
          document.version() + 1,
          document.ownerId(),
          document.title(),
          document.body(),
          boundedAcl,
          document.deletedAt(),
          document.embeddingModel(),
          document.embeddingVersion(),
          document.embeddingDim(),
          document.createdAt(),
          now));
    });
  }

  public VectorView.QueryResponse query(
      TenantId tenantId,
      ActorId actor,
      String text,
      float[] vector,
      Integer topK,
      String mode,
      String model,
      String version) {
    int k = RetrievalBounds.requireTopK(topK, properties.retrieval().maxTopK());
    String retrievalMode = RetrievalBounds.requireMode(mode);
    EmbeddingVector queryVector = resolveVector(vector, text, model, version);
    if ("hybrid".equals(retrievalMode) && (text == null || text.isBlank())) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Hybrid retrieval requires text");
    }
    int candidateK = properties.retrieval().candidateK();
    boolean approximate = "ann".equals(retrievalMode);
    List<RankedHit> ranked = unitOfWork.call(() -> {
      List<RankedHit> vectorHits = store.exactSearch(
          tenantId,
          actor.value(),
          queryVector,
          embeddings.model(),
          embeddings.version(),
          embeddings.dimension(),
          "hybrid".equals(retrievalMode) ? candidateK : k,
          approximate,
          properties.retrieval().hnswEfSearch());
      if ("hybrid".equals(retrievalMode)) {
        List<RankedHit> lexicalHits = store.lexicalSearch(tenantId, actor.value(), text, candidateK);
        return fuse(vectorHits, lexicalHits, k);
      }
      return vectorHits;
    });
    metrics.record("query", retrievalMode);
    return new VectorView.QueryResponse(
        retrievalMode,
        embeddings.model(),
        embeddings.version(),
        ranked.stream()
            .map(hit -> new VectorView.HitView(hit.documentId(), hit.sourceId(), hit.title(), hit.score()))
            .toList());
  }

  public VectorView.DiagnosticsResponse diagnostics() {
    store.requireVectorExtension();
    DocumentStore.Diagnostics diagnostics = store.diagnostics();
    return new VectorView.DiagnosticsResponse(
        diagnostics.liveDocuments(),
        diagnostics.chunks(),
        diagnostics.extensionVersion(),
        "local-fixture is a deterministic geometry fixture, not a semantic-quality model");
  }

  public int reembed() {
    return unitOfWork.call(() -> {
      List<DocumentRecord> documents = store.liveDocuments(200);
      int updated = 0;
      for (DocumentRecord document : documents) {
        store.deleteChunks(document.tenantId(), document.id());
        List<String> chunks = DocumentChunking.split(document.body());
        for (int i = 0; i < chunks.size(); i++) {
          store.insertChunk(new ChunkRecord(
              document.tenantId(),
              document.id(),
              UUID.randomUUID(),
              i,
              chunks.get(i),
              document.sourceId(),
              document.version(),
              embeddings.embed(chunks.get(i)),
              embeddings.model(),
              embeddings.version(),
              embeddings.dimension()));
          updated++;
        }
      }
      metrics.record("reembed", "ok");
      return updated;
    });
  }

  public void rebuildIndex() {
    store.rebuildIndex();
    metrics.record("rebuild", "ok");
  }

  private EmbeddingVector resolveVector(float[] vector, String text, String model, String version) {
    if (model != null || version != null) {
      VectorMath.requireCompatible(
          model == null ? embeddings.model() : model,
          version == null ? embeddings.version() : version,
          embeddings.dimension(),
          embeddings.model(),
          embeddings.version(),
          embeddings.dimension());
    }
    if (vector != null) {
      return EmbeddingVector.of(vector, embeddings.dimension());
    }
    if (text == null || text.isBlank()) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Query text or vector is required");
    }
    return embeddings.embed(text);
  }

  private List<RankedHit> fuse(List<RankedHit> vectorHits, List<RankedHit> lexicalHits, int topK) {
    Map<String, RankedHit> byId = new LinkedHashMap<>();
    List<String> vectorIds = new ArrayList<>();
    List<String> lexicalIds = new ArrayList<>();
    for (RankedHit hit : vectorHits) {
      byId.putIfAbsent(hit.documentId().toString(), hit);
      vectorIds.add(hit.documentId().toString());
    }
    for (RankedHit hit : lexicalHits) {
      byId.putIfAbsent(hit.documentId().toString(), hit);
      lexicalIds.add(hit.documentId().toString());
    }
    List<String> fused = ReciprocalRankFusion.fuse(vectorIds, lexicalIds, properties.retrieval().rrfK(), topK);
    List<RankedHit> ranked = new ArrayList<>();
    for (int i = 0; i < fused.size(); i++) {
      RankedHit hit = byId.get(fused.get(i));
      double score = 1.0 / (properties.retrieval().rrfK() + i + 1);
      ranked.add(new RankedHit(hit.documentId(), hit.sourceId(), hit.title(), score));
    }
    return ranked;
  }

  private static VectorView.DocumentView toView(DocumentRecord document) {
    return new VectorView.DocumentView(
        document.id(),
        document.sourceId(),
        document.version(),
        document.title(),
        document.acl(),
        document.embeddingModel(),
        document.embeddingVersion(),
        document.embeddingDim());
  }
}
