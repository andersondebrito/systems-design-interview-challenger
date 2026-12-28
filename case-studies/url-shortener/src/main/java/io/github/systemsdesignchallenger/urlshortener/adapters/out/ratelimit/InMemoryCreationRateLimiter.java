package io.github.systemsdesignchallenger.urlshortener.adapters.out.ratelimit;

import io.github.systemsdesignchallenger.urlshortener.application.CreationRateLimiter;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import io.github.systemsdesignchallenger.urlshortener.domain.TokenBucket;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryCreationRateLimiter implements CreationRateLimiter {
  private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
  private final int capacity;
  private final double refillPerSecond;
  private final int maxOwners;

  public InMemoryCreationRateLimiter(int capacity, double refillPerSecond, int maxOwners) {
    this.capacity = capacity;
    this.refillPerSecond = refillPerSecond;
    this.maxOwners = maxOwners;
  }

  @Override
  public Decision tryAcquire(OwnerId owner, Instant now) {
    if (buckets.size() >= maxOwners && !buckets.containsKey(owner.value())) {
      var keys = buckets.keys();
      if (keys.hasMoreElements()) {
        buckets.remove(keys.nextElement());
      }
    }
    TokenBucket bucket = buckets.computeIfAbsent(
        owner.value(), ignored -> new TokenBucket(capacity, refillPerSecond, now));
    if (bucket.tryAcquire(now)) {
      return new Decision(true, java.time.Duration.ZERO);
    }
    return new Decision(false, bucket.retryAfter(now));
  }
}
