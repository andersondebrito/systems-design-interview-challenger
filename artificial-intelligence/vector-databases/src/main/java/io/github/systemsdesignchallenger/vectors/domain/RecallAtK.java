package io.github.systemsdesignchallenger.vectors.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RecallAtK {
  private RecallAtK() {}

  public static double compute(List<String> retrieved, Set<String> relevant, int k) {
    if (k < 1) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "K must be positive");
    }
    if (relevant == null || relevant.isEmpty()) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Relevant set is required");
    }
    Set<String> top = new HashSet<>();
    if (retrieved != null) {
      retrieved.stream().limit(k).forEach(top::add);
    }
    long hits = relevant.stream().filter(top::contains).count();
    return (double) hits / relevant.size();
  }
}
