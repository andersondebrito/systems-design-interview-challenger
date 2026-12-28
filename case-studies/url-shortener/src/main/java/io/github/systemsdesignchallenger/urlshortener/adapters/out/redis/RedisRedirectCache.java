package io.github.systemsdesignchallenger.urlshortener.adapters.out.redis;

import io.github.systemsdesignchallenger.urlshortener.application.CacheUnavailableException;
import io.github.systemsdesignchallenger.urlshortener.application.RedirectCache;
import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import java.time.Duration;
import java.time.Instant;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

public final class RedisRedirectCache implements RedirectCache {
  static final String PREFIX = "urlshortener:link:";
  private static final String NEGATIVE = "NEG";

  private final StringRedisTemplate redis;

  public RedisRedirectCache(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public CacheLookup get(String code) {
    try {
      String raw = redis.opsForValue().get(PREFIX + code);
      if (raw == null) {
        return new CacheLookup.Miss();
      }
      if (NEGATIVE.equals(raw)) {
        return new CacheLookup.Negative();
      }
      return new CacheLookup.Hit(decode(raw));
    } catch (DataAccessException ex) {
      throw new CacheUnavailableException(ex);
    }
  }

  @Override
  public void put(String code, CachedRedirect value, Duration ttl) {
    if (ttl.isZero() || ttl.isNegative()) {
      return;
    }
    try {
      redis.opsForValue().set(PREFIX + code, encode(value), ttl);
    } catch (DataAccessException ex) {
      throw new CacheUnavailableException(ex);
    }
  }

  @Override
  public void putNegative(String code, Duration ttl) {
    try {
      redis.opsForValue().set(PREFIX + code, NEGATIVE, ttl);
    } catch (DataAccessException ex) {
      throw new CacheUnavailableException(ex);
    }
  }

  @Override
  public void evict(String code) {
    try {
      redis.delete(PREFIX + code);
    } catch (DataAccessException ex) {
      throw new CacheUnavailableException(ex);
    }
  }

  static String encode(CachedRedirect value) {
    String expiry = value.expiresAt() == null ? "-" : value.expiresAt().toString();
    return "v1\n" + value.status().name() + "\n" + value.version() + "\n" + expiry + "\n" + value.destination();
  }

  static CachedRedirect decode(String raw) {
    String[] parts = raw.split("\n", 5);
    if (parts.length != 5 || !"v1".equals(parts[0])) {
      throw new IllegalArgumentException("Cache value is invalid");
    }
    Instant expires = "-".equals(parts[3]) ? null : Instant.parse(parts[3]);
    return new CachedRedirect(LinkStatus.valueOf(parts[1]), Long.parseLong(parts[2]), expires, parts[4]);
  }
}
