package io.github.systemsdesignchallenger.ratelimiter.application;

public interface LimiterMetrics {
  void record(String policy, String decision);
}
