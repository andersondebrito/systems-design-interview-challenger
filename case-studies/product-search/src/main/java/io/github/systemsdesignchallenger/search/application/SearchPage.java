package io.github.systemsdesignchallenger.search.application;

import java.util.List;
import java.util.Map;

public record SearchPage(
    List<SearchHit> hits,
    String nextCursor,
    Map<String, Long> facets,
    Freshness freshness) {

  public record Freshness(String policy, long catalogVersion, long indexedVersion, boolean lagging) {}
}
