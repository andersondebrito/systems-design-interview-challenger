package io.github.systemsdesignchallenger.feed.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeedCache {
  Optional<CachedPage> get(String userId);

  void put(String userId, CachedPage page);

  void evict(String userId);

  record CachedPage(long version, List<UUID> postIds) {}
}
