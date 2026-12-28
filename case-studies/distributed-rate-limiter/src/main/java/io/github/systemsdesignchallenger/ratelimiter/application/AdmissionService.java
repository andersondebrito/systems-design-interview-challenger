package io.github.systemsdesignchallenger.ratelimiter.application;

import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.BucketKey;
import io.github.systemsdesignchallenger.ratelimiter.domain.FailMode;
import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;
import io.github.systemsdesignchallenger.ratelimiter.domain.PrincipalId;
import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AdmissionService {
  private static final Logger log = LoggerFactory.getLogger(AdmissionService.class);

  private final PolicyCatalog policies;
  private final AdmissionStore store;
  private final LimiterMetrics metrics;

  public AdmissionService(PolicyCatalog policies, AdmissionStore store, LimiterMetrics metrics) {
    this.policies = policies;
    this.store = store;
    this.metrics = metrics;
  }

  public AdmissionDecision admit(PrincipalId principal, String policyName, Integer cost) {
    Policy policy = policies.require(policyName);
    int checked = policy.requireCost(cost);
    String key = BucketKey.of(principal, policy);
    try {
      AdmissionDecision decision = store.admit(key, policy, checked);
      metrics.record(policy.name(), decision.outcome());
      if (!decision.allowed()) {
        throw new RateLimitException(RateLimitException.Kind.DENIED, "Rate limit exceeded", decision);
      }
      return decision;
    } catch (RateLimitException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      if (policy.failMode() == FailMode.OPEN) {
        metrics.record(policy.name(), "fail_open");
        log.warn("Rate limiter dependency unavailable; fail-open policy={}", policy.name());
        return AdmissionDecision.failOpen(policy.capacity(), policy.name());
      }
      metrics.record(policy.name(), "unavailable");
      log.warn("Rate limiter dependency unavailable; fail-closed policy={}", policy.name());
      throw new RateLimitException(RateLimitException.Kind.UNAVAILABLE, "Rate limiter dependency unavailable");
    }
  }
}
