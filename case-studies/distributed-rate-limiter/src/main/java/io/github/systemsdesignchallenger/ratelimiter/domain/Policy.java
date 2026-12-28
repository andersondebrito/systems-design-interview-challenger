package io.github.systemsdesignchallenger.ratelimiter.domain;

import java.util.regex.Pattern;

public record Policy(
    String name,
    int capacity,
    long refillMilliPerSecond,
    int maxCost,
    int ttlSeconds,
    FailMode failMode) {

  private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9-]{0,31}$");

  public Policy {
    if (name == null || !NAME.matcher(name).matches()) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Policy name is invalid");
    }
    if (capacity < 1 || capacity > 10_000) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Capacity is out of bounds");
    }
    if (refillMilliPerSecond < 0 || refillMilliPerSecond > 1_000_000L) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Refill is out of bounds");
    }
    if (maxCost < 1 || maxCost > capacity) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Max cost is out of bounds");
    }
    if (ttlSeconds < 1 || ttlSeconds > 3_600) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "TTL is out of bounds");
    }
    if (failMode == null) {
      throw new RateLimitException(RateLimitException.Kind.INVALID_REQUEST, "Fail mode is required");
    }
  }

  public int requireCost(Integer cost) {
    if (cost == null || cost < 1 || cost > maxCost) {
      throw new RateLimitException(
          RateLimitException.Kind.INVALID_REQUEST, "Cost must be between 1 and " + maxCost);
    }
    return cost;
  }
}
