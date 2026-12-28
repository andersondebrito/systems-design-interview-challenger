package io.github.systemsdesignchallenger.urlshortener.application;

import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import java.time.Duration;
import java.time.Instant;

public interface RedirectCache {
  CacheLookup get(String code);

  void put(String code, CachedRedirect value, Duration ttl);

  void putNegative(String code, Duration ttl);

  void evict(String code);

  sealed interface CacheLookup {
    record Hit(CachedRedirect value) implements CacheLookup {}

    record Negative() implements CacheLookup {}

    record Miss() implements CacheLookup {}
  }

  record CachedRedirect(LinkStatus status, long version, Instant expiresAt, String destination) {}
}
