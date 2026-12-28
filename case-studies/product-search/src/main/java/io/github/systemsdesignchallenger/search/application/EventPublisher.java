package io.github.systemsdesignchallenger.search.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
