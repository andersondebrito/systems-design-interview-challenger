package io.github.systemsdesignchallenger.rag.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class EvalMetrics {
  private EvalMetrics() {}

  public static double recallAtK(List<String> retrieved, Set<String> relevant, int k) {
    if (k < 1) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "K must be positive");
    }
    if (relevant == null || relevant.isEmpty()) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Relevant set is required");
    }
    Set<String> top = new HashSet<>();
    if (retrieved != null) {
      retrieved.stream().limit(k).forEach(top::add);
    }
    long hits = relevant.stream().filter(top::contains).count();
    return (double) hits / relevant.size();
  }

  public static double citationValidity(int validCitations, int citedAnswers) {
    if (citedAnswers < 0 || validCitations < 0 || validCitations > citedAnswers) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Citation counts are invalid");
    }
    if (citedAnswers == 0) {
      return 1.0;
    }
    return (double) validCitations / citedAnswers;
  }

  public static double abstentionRate(int abstained, int cases) {
    if (cases < 1 || abstained < 0 || abstained > cases) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Abstention counts are invalid");
    }
    return (double) abstained / cases;
  }
}
