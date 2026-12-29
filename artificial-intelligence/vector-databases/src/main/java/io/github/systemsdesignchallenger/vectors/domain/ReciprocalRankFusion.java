package io.github.systemsdesignchallenger.vectors.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ReciprocalRankFusion {
  private ReciprocalRankFusion() {}

  public static List<String> fuse(List<String> first, List<String> second, int rrfK, int topK) {
    if (rrfK < 1 || topK < 1) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "RRF bounds are invalid");
    }
    Map<String, Double> scores = new LinkedHashMap<>();
    addRanks(scores, first, rrfK);
    addRanks(scores, second, rrfK);
    List<Map.Entry<String, Double>> ranked = new ArrayList<>(scores.entrySet());
    ranked.sort(Comparator
        .<Map.Entry<String, Double>>comparingDouble(Map.Entry::getValue)
        .reversed()
        .thenComparing(Map.Entry::getKey));
    return ranked.stream().limit(topK).map(Map.Entry::getKey).toList();
  }

  private static void addRanks(Map<String, Double> scores, List<String> ranking, int rrfK) {
    if (ranking == null) {
      return;
    }
    for (int i = 0; i < ranking.size(); i++) {
      String id = ranking.get(i);
      if (id == null || id.isBlank()) {
        throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Ranking id is invalid");
      }
      scores.merge(id, 1.0 / (rrfK + i + 1), Double::sum);
    }
  }
}
