package io.github.systemsdesignchallenger.notifications.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Kafka kafka, Workers workers, Retry retry, Duration providerTimeout, List<Client> clients) {

  public AppProperties {
    if (kafka == null || kafka.topic() == null || kafka.topic().isBlank() || kafka.group() == null || kafka.group().isBlank()) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (retry == null || retry.maxAttempts() < 1 || retry.baseDelay() == null || retry.jitterBoundMs() < 0) {
      throw new IllegalStateException("Retry policy is required");
    }
    if (providerTimeout == null || providerTimeout.isZero() || providerTimeout.isNegative()) {
      throw new IllegalStateException("Provider timeout is required");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (client.username() == null || client.password() == null || client.password().isBlank()
          || client.role() == null || client.role().isBlank()) {
        throw new IllegalStateException("Each synthetic client needs a username, role, and a non-blank password");
      }
    }
  }

  public record Kafka(String topic, String group) {}

  public record Workers(boolean enabled, int batchSize) {}

  public record Retry(int maxAttempts, Duration baseDelay, int jitterBoundMs) {}

  public record Client(String username, String password, String role) {}
}
