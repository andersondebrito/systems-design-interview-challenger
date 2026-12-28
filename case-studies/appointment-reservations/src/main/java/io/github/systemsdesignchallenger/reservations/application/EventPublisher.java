package io.github.systemsdesignchallenger.reservations.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
