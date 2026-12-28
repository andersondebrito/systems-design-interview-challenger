package io.github.systemsdesignchallenger.ratelimiter.domain;

public final class BucketKey {
  private BucketKey() {}

  public static String of(PrincipalId principal, Policy policy) {
    return "rl:{" + principal.value() + ":" + policy.name() + "}";
  }
}
