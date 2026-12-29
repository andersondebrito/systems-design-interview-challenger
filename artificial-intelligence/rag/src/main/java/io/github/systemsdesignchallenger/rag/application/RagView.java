package io.github.systemsdesignchallenger.rag.application;

import java.util.List;
import java.util.UUID;

public final class RagView {
  private RagView() {}

  public record DocumentView(
      UUID id,
      String sourceId,
      long version,
      String title,
      List<String> acl,
      String embeddingModel,
      String embeddingVersion,
      int embeddingDim) {}

  public record AskResponse(
      String answer,
      List<CitationView> citations,
      boolean abstained,
      String reason,
      String provider,
      String embeddingModel,
      List<CitationView> retrieved) {}

  public record CitationView(UUID chunkId, UUID documentId, String sourceId, String location) {}

  public record DiagnosticsResponse(
      int liveDocuments,
      int chunks,
      String extensionVersion,
      String provider,
      boolean realProviderEnabled,
      String note) {}
}
