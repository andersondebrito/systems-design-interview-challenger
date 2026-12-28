package io.github.systemsdesignchallenger.feed.adapters.out.redis;

import io.github.systemsdesignchallenger.feed.application.FeedCache;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

public final class RedisFeedCache implements FeedCache {
  static final String PREFIX = "feed:first:";

  private final StringRedisTemplate redis;
  private final Duration ttl;
  private final int maxPageSize;

  public RedisFeedCache(StringRedisTemplate redis, Duration ttl, int maxPageSize) {
    this.redis = redis;
    this.ttl = ttl;
    this.maxPageSize = maxPageSize;
  }

  @Override
  public Optional<CachedPage> get(String userId) {
    try {
      String raw = redis.opsForValue().get(PREFIX + userId);
      if (raw == null) {
        return Optional.empty();
      }
      return Optional.of(decode(raw));
    } catch (DataAccessException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  @Override
  public void put(String userId, CachedPage page) {
    if (page.postIds().size() > maxPageSize) {
      return;
    }
    try {
      redis.opsForValue().set(PREFIX + userId, encode(page), ttl);
    } catch (DataAccessException ex) {
      // Cache is optional. The feed still reads PostgreSQL.
    }
  }

  @Override
  public void evict(String userId) {
    try {
      redis.delete(PREFIX + userId);
    } catch (DataAccessException ex) {
      // Cache is optional.
    }
  }

  static String encode(CachedPage page) {
    StringBuilder builder = new StringBuilder();
    builder.append(page.version());
    for (UUID id : page.postIds()) {
      builder.append(',').append(id);
    }
    return builder.toString();
  }

  static CachedPage decode(String raw) {
    String[] parts = raw.split(",");
    long version = Long.parseLong(parts[0]);
    List<UUID> ids = new ArrayList<>();
    for (int i = 1; i < parts.length; i++) {
      ids.add(UUID.fromString(parts[i]));
    }
    return new CachedPage(version, ids);
  }
}
