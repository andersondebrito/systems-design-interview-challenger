package io.github.systemsdesignchallenger.ratelimiter.application;

import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;
import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import java.util.Map;

public final class PolicyCatalog {
  private final Map<String, Policy> policies;

  public PolicyCatalog(Map<String, Policy> policies) {
    this.policies = Map.copyOf(policies);
  }

  public Policy require(String name) {
    Policy policy = policies.get(name);
    if (policy == null) {
      throw new RateLimitException(RateLimitException.Kind.UNKNOWN_POLICY, "Policy is not configured");
    }
    return policy;
  }
}
