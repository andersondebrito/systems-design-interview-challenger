package io.github.systemsdesignchallenger.checkout.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
