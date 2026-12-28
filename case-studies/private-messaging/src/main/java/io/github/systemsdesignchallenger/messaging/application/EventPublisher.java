package io.github.systemsdesignchallenger.messaging.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
