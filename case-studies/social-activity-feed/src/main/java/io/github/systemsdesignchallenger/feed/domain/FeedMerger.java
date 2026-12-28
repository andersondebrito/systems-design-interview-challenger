package io.github.systemsdesignchallenger.feed.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FeedMerger {
  private FeedMerger() {}

  public static List<RankedPost> merge(List<RankedPost> inbox, List<RankedPost> pulled, FeedCursor cursor, int limit) {
    Map<UUID, RankedPost> unique = new LinkedHashMap<>();
    addAll(unique, inbox);
    addAll(unique, pulled);
    List<RankedPost> ranked = new ArrayList<>(unique.values());
    ranked.sort(null);
    List<RankedPost> page = new ArrayList<>();
    for (RankedPost post : ranked) {
      if (cursor != null && !cursor.isBefore(post.createdAt(), post.id())) {
        continue;
      }
      page.add(post);
      if (page.size() == limit) {
        break;
      }
    }
    return page;
  }

  private static void addAll(Map<UUID, RankedPost> unique, List<RankedPost> posts) {
    if (posts == null) {
      return;
    }
    for (RankedPost post : posts) {
      unique.putIfAbsent(post.id(), post);
    }
  }
}
