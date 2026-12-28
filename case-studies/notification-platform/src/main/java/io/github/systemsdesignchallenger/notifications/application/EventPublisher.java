package io.github.systemsdesignchallenger.notifications.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
