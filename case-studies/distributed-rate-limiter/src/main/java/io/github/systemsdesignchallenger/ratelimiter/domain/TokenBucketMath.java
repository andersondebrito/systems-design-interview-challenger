package io.github.systemsdesignchallenger.ratelimiter.domain;

public final class TokenBucketMath {
  public static final long SCALE = 1_000L;

  private TokenBucketMath() {}

  public record Result(BucketState state, AdmissionDecision decision) {}

  public static Result apply(BucketState current, Policy policy, int cost, long nowMicros) {
    int checkedCost = policy.requireCost(cost);
    long capacity = policy.capacity() * SCALE;
    long costMilli = checkedCost * SCALE;
    long tokens;
    long ts;
    if (current == null) {
      tokens = capacity;
      ts = nowMicros;
    } else {
      tokens = current.tokensMilli();
      ts = current.timestampMicros();
    }

    long elapsed = nowMicros - ts;
    if (elapsed < 0) {
      elapsed = 0;
    }
    long maxElapsed = policy.ttlSeconds() * 1_000_000L;
    if (elapsed > maxElapsed) {
      elapsed = maxElapsed;
    }

    if (elapsed > 0 && policy.refillMilliPerSecond() > 0 && tokens < capacity) {
      long added = (elapsed * policy.refillMilliPerSecond()) / 1_000_000L;
      if (added > 0) {
        tokens = Math.min(capacity, tokens + added);
        long consumed = (added * 1_000_000L) / policy.refillMilliPerSecond();
        ts = ts + consumed;
        if (ts > nowMicros) {
          ts = nowMicros;
        }
      }
    } else if (tokens >= capacity) {
      tokens = capacity;
      ts = nowMicros;
    }

    boolean allowed = tokens >= costMilli;
    long retry = 0L;
    if (allowed) {
      tokens -= costMilli;
      ts = nowMicros;
    } else {
      retry = retryAfterSeconds(costMilli - tokens, policy);
    }

    if (tokens < 0) {
      tokens = 0;
    }
    if (tokens > capacity) {
      tokens = capacity;
    }

    int remaining = (int) (tokens / SCALE);
    AdmissionDecision decision = allowed
        ? AdmissionDecision.allowed(remaining, policy.capacity(), policy.name())
        : AdmissionDecision.denied(remaining, retry, policy.capacity(), policy.name());
    return new Result(new BucketState(tokens, ts), decision);
  }

  public static long retryAfterSeconds(long missingMilli, Policy policy) {
    if (policy.refillMilliPerSecond() <= 0) {
      return policy.ttlSeconds();
    }
    long seconds = (missingMilli + policy.refillMilliPerSecond() - 1) / policy.refillMilliPerSecond();
    return Math.max(1L, seconds);
  }
}
