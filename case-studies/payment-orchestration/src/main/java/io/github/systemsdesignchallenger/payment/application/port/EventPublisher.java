package io.github.systemsdesignchallenger.payment.application.port;

public interface EventPublisher {
  void publish(String key, String payload);
}
