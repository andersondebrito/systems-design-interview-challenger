package io.github.systemsdesignchallenger.rag.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CitationRules {
  private CitationRules() {}

  public static void requireGrounded(boolean abstained, List<UUID> citationIds, Set<UUID> retrievedIds) {
    if (retrievedIds == null) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Retrieved evidence is required");
    }
    if (abstained) {
      if (citationIds != null && !citationIds.isEmpty()) {
        throw new RagException(RagException.Kind.INVALID_REQUEST, "Abstained answers must not cite sources");
      }
      return;
    }
    if (citationIds == null || citationIds.isEmpty()) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "A grounded answer requires citations");
    }
    Set<UUID> seen = new HashSet<>();
    for (UUID citationId : citationIds) {
      if (citationId == null || !retrievedIds.contains(citationId) || !seen.add(citationId)) {
        throw new RagException(RagException.Kind.INVALID_REQUEST, "Citation id is unsupported");
      }
    }
  }
}
