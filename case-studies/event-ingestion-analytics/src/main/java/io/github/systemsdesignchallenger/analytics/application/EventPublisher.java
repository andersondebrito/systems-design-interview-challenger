package io.github.systemsdesignchallenger.analytics.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
