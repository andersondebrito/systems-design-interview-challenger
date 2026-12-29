package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.application.AnswerProvider.AnswerDraft;
import io.github.systemsdesignchallenger.rag.application.port.KnowledgeStore;
import io.github.systemsdesignchallenger.rag.application.port.KnowledgeStore.ChunkRecord;
import io.github.systemsdesignchallenger.rag.application.port.KnowledgeStore.DocumentRecord;
import io.github.systemsdesignchallenger.rag.application.port.KnowledgeStore.RetrievedChunk;
import io.github.systemsdesignchallenger.rag.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.rag.config.AppProperties;
import io.github.systemsdesignchallenger.rag.domain.AccessRules;
import io.github.systemsdesignchallenger.rag.domain.ActorId;
import io.github.systemsdesignchallenger.rag.domain.CitationRules;
import io.github.systemsdesignchallenger.rag.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.rag.domain.KnowledgeChunking;
import io.github.systemsdesignchallenger.rag.domain.PromptAssembly;
import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.AssembledPrompt;
import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.DataChunk;
import io.github.systemsdesignchallenger.rag.domain.RagBounds;
import io.github.systemsdesignchallenger.rag.domain.RagException;
import io.github.systemsdesignchallenger.rag.domain.TenantId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AskService {
  private static final Logger log = LoggerFactory.getLogger(AskService.class);

  private final KnowledgeStore store;
  private final UnitOfWork unitOfWork;
  private final EmbeddingProvider embeddings;
  private final AnswerProvider answers;
  private final Clock clock;
  private final RagMetrics metrics;
  private final AppProperties properties;

  public AskService(
      KnowledgeStore store,
      UnitOfWork unitOfWork,
      EmbeddingProvider embeddings,
      AnswerProvider answers,
      Clock clock,
      RagMetrics metrics,
      AppProperties properties) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.embeddings = embeddings;
    this.answers = answers;
    this.clock = clock;
    this.metrics = metrics;
    this.properties = properties;
  }

  public RagView.DocumentView create(
      TenantId tenantId, ActorId actor, String role, String sourceId, String title, String body, List<String> acl) {
    AccessRules.requireWrite(role);
    String boundedSource = RagBounds.requireSourceId(sourceId);
    String boundedTitle = RagBounds.requireText(title, 80);
    String boundedBody = RagBounds.requireText(body, 2000);
    List<String> boundedAcl = RagBounds.requireAcl(acl);
    Instant now = clock.instant();
    UUID documentId = UUID.randomUUID();
    try {
      return unitOfWork.call(() -> {
        if (store.findLiveBySource(tenantId, boundedSource).isPresent()) {
          throw new RagException(RagException.Kind.CONFLICT, "Live source id already exists");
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
        List<String> chunks = KnowledgeChunking.split(
            boundedBody, properties.chunking().maxChars(), properties.chunking().maxChunks());
        for (int i = 0; i < chunks.size(); i++) {
          store.insertChunk(new ChunkRecord(
              tenantId,
              documentId,
              KnowledgeChunking.stableChunkId(tenantId.value(), boundedSource, 1, i),
              i,
              chunks.get(i),
              boundedSource,
              1,
              KnowledgeChunking.location(boundedSource, i),
              embeddings.embed(chunks.get(i)),
              embeddings.model(),
              embeddings.version(),
              embeddings.dimension()));
        }
        metrics.record("create", "ok");
        log.info("knowledge create status=ok chunks={}", chunks.size());
        return toView(document);
      });
    } catch (RagException ex) {
      metrics.record("create", ex.kind().name().toLowerCase());
      throw ex;
    }
  }

  public void delete(TenantId tenantId, ActorId actor, String role, UUID documentId) {
    unitOfWork.call(() -> {
      DocumentRecord document = store.findLive(tenantId, documentId)
          .orElseThrow(() -> new RagException(RagException.Kind.NOT_FOUND, "Document was not found"));
      if (!AccessRules.canDelete(role, actor.value(), document.ownerId())) {
        throw new RagException(RagException.Kind.FORBIDDEN, "Delete is not allowed");
      }
      store.markDeleted(tenantId, documentId, clock.instant());
      metrics.record("delete", "ok");
      log.info("knowledge delete status=ok");
      return null;
    });
  }

  public RagView.DocumentView replaceAcl(
      TenantId tenantId, ActorId actor, String role, UUID documentId, List<String> acl) {
    AccessRules.requireWrite(role);
    List<String> boundedAcl = RagBounds.requireAcl(acl);
    return unitOfWork.call(() -> {
      DocumentRecord document = store.findLive(tenantId, documentId)
          .orElseThrow(() -> new RagException(RagException.Kind.NOT_FOUND, "Document was not found"));
      if (!AccessRules.canDelete(role, actor.value(), document.ownerId())) {
        throw new RagException(RagException.Kind.FORBIDDEN, "ACL update is not allowed");
      }
      Instant now = clock.instant();
      store.replaceAcl(tenantId, documentId, boundedAcl, document.version() + 1, now);
      metrics.record("acl", "ok");
      log.info("knowledge acl status=ok");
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

  public RagView.AskResponse ask(TenantId tenantId, ActorId actor, String query, Integer topK) {
    String boundedQuery = RagBounds.requireQuery(query, properties.retrieval().maxQueryChars());
    int k = RagBounds.requireTopK(topK, properties.retrieval().maxTopK());
    EmbeddingVector queryVector = embeddings.embed(boundedQuery);
    List<RetrievedChunk> retrieved = unitOfWork.call(() -> store.exactRetrieve(
        tenantId,
        actor.value(),
        queryVector,
        embeddings.model(),
        embeddings.version(),
        embeddings.dimension(),
        k));
    List<RagView.CitationView> retrievedViews = retrieved.stream()
        .map(chunk -> new RagView.CitationView(chunk.chunkId(), chunk.documentId(), chunk.sourceId(), chunk.location()))
        .toList();
    if (retrieved.isEmpty()) {
      return abstain("no-evidence", retrievedViews);
    }
    List<DataChunk> data = retrieved.stream()
        .map(chunk -> new DataChunk(chunk.chunkId().toString(), chunk.location(), chunk.body()))
        .toList();
    AssembledPrompt prompt = PromptAssembly.assemble(boundedQuery, data);
    if (prompt.contextChars() > properties.provider().maxContextChars()) {
      return abstain("budget", retrievedViews);
    }
    AnswerDraft draft = answers.generate(
        prompt,
        Duration.ofMillis(properties.provider().timeoutMs()),
        properties.provider().maxAnswerChars());
    Set<UUID> retrievedIds = new LinkedHashSet<>();
    retrieved.forEach(chunk -> retrievedIds.add(chunk.chunkId()));
    CitationRules.requireGrounded(draft.abstained(), draft.citationIds(), retrievedIds);
    if (draft.abstained()) {
      return abstain(draft.reason(), retrievedViews);
    }
    List<RagView.CitationView> citations = new ArrayList<>();
    for (UUID citationId : draft.citationIds()) {
      RetrievedChunk chunk = retrieved.stream()
          .filter(item -> item.chunkId().equals(citationId))
          .findFirst()
          .orElseThrow(() -> new RagException(RagException.Kind.INVALID_REQUEST, "Citation id is unsupported"));
      citations.add(new RagView.CitationView(chunk.chunkId(), chunk.documentId(), chunk.sourceId(), chunk.location()));
    }
    metrics.record("ask", "grounded");
    log.info("ask status=grounded citations={}", citations.size());
    return new RagView.AskResponse(
        draft.answer(),
        List.copyOf(citations),
        false,
        draft.reason(),
        answers.name(),
        embeddings.model(),
        retrievedViews);
  }

  public RagView.DiagnosticsResponse diagnostics() {
    store.requireVectorExtension();
    KnowledgeStore.Diagnostics diagnostics = store.diagnostics();
    return new RagView.DiagnosticsResponse(
        diagnostics.liveDocuments(),
        diagnostics.chunks(),
        diagnostics.extensionVersion(),
        answers.name(),
        properties.provider().real().enabled(),
        "local-fixture and extractive-stub are deterministic study fakes, not semantic models");
  }

  private RagView.AskResponse abstain(String reason, List<RagView.CitationView> retrieved) {
    metrics.record("ask", "abstained");
    log.info("ask status=abstained reason={}", reason);
    return new RagView.AskResponse("", List.of(), true, reason, answers.name(), embeddings.model(), retrieved);
  }

  private static RagView.DocumentView toView(DocumentRecord document) {
    return new RagView.DocumentView(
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
