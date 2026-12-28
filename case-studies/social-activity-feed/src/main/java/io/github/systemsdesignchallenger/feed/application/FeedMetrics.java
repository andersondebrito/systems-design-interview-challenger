package io.github.systemsdesignchallenger.feed.application;

public interface FeedMetrics {
  void record(String action, String outcome);
}
