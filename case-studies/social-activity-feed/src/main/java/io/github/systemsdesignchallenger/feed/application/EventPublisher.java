package io.github.systemsdesignchallenger.feed.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
