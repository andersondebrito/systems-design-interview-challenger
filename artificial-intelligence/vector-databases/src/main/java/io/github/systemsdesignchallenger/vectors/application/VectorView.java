package io.github.systemsdesignchallenger.vectors.application;

import java.util.List;
import java.util.UUID;

public final class VectorView {
  private VectorView() {}

  public record DocumentView(
      UUID id,
      String sourceId,
      long version,
      String title,
      List<String> acl,
      String embeddingModel,
      String embeddingVersion,
      int embeddingDim) {}

  public record QueryResponse(String mode, String embeddingModel, String embeddingVersion, List<HitView> hits) {}

  public record HitView(UUID documentId, String sourceId, String title, double score) {}

  public record DiagnosticsResponse(int liveDocuments, int chunks, String extensionVersion, String fixtureLabel) {}
}
