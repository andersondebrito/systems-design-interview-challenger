package io.github.systemsdesignchallenger.ratelimiter.adapters.out.redis;

import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionStore;
import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;
import io.github.systemsdesignchallenger.ratelimiter.domain.TokenBucketMath;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

public final class RedisAdmissionStore implements AdmissionStore {
  private final StringRedisTemplate redis;
  private final DefaultRedisScript<List> script;

  public RedisAdmissionStore(StringRedisTemplate redis, DefaultRedisScript<List> script) {
    this.redis = redis;
    this.script = script;
  }

  @Override
  @SuppressWarnings("unchecked")
  public AdmissionDecision admit(String key, Policy policy, int cost) {
    List<Long> result = redis.execute(
        script,
        List.of(key),
        Integer.toString(policy.capacity()),
        Long.toString(policy.refillMilliPerSecond()),
        Integer.toString(cost),
        Integer.toString(policy.ttlSeconds()),
        Long.toString(TokenBucketMath.SCALE));
    if (result == null || result.size() < 4) {
      throw new IllegalStateException("Token bucket script returned no decision");
    }
    boolean allowed = result.get(0) == 1L;
    int remaining = result.get(1).intValue();
    long retry = result.get(2);
    int limit = result.get(3).intValue();
    if (allowed) {
      return AdmissionDecision.allowed(remaining, limit, policy.name());
    }
    return AdmissionDecision.denied(remaining, retry, limit, policy.name());
  }
}
