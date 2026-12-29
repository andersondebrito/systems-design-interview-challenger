package io.github.systemsdesignchallenger.recruitment.application;

public interface EventPublisher {
  void publish(String key, String payload);
}
