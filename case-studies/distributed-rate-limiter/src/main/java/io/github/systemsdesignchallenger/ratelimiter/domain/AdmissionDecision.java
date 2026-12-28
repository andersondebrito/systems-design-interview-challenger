package io.github.systemsdesignchallenger.ratelimiter.domain;

public record AdmissionDecision(
    boolean allowed,
    int remaining,
    long retryAfterSeconds,
    int limit,
    String policy,
    String outcome) {

  public static AdmissionDecision allowed(int remaining, int limit, String policy) {
    return new AdmissionDecision(true, remaining, 0L, limit, policy, "allow");
  }

  public static AdmissionDecision denied(int remaining, long retryAfterSeconds, int limit, String policy) {
    return new AdmissionDecision(false, remaining, retryAfterSeconds, limit, policy, "deny");
  }

  public static AdmissionDecision failOpen(int limit, String policy) {
    return new AdmissionDecision(true, limit, 0L, limit, policy, "fail_open");
  }
}
