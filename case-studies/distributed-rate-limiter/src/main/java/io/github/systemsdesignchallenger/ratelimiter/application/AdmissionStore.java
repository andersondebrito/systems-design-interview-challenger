package io.github.systemsdesignchallenger.ratelimiter.application;

import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;

public interface AdmissionStore {
  AdmissionDecision admit(String key, Policy policy, int cost);
}
