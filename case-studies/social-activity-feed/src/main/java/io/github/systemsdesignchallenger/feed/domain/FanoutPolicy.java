package io.github.systemsdesignchallenger.feed.domain;

public final class FanoutPolicy {
  private FanoutPolicy() {}

  public static FanoutMode modeFor(int followerCount, int celebrityThreshold) {
    if (followerCount < 0 || celebrityThreshold < 1) {
      throw new FeedException(FeedException.Kind.INVALID_REQUEST, "Fan-out threshold is invalid");
    }
    return followerCount >= celebrityThreshold ? FanoutMode.PULL : FanoutMode.PUSH;
  }
}
