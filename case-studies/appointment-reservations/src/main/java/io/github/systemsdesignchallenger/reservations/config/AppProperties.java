package io.github.systemsdesignchallenger.reservations.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Duration holdTtl, Kafka kafka, Workers workers, List<Client> clients) {

  public AppProperties {
    if (holdTtl == null || holdTtl.isZero() || holdTtl.isNegative() || holdTtl.compareTo(Duration.ofHours(1)) > 0) {
      throw new IllegalStateException("Hold TTL must be between 1 second and 1 hour");
    }
    if (kafka == null || kafka.topic() == null || kafka.topic().isBlank() || kafka.group() == null || kafka.group().isBlank()) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (client.username() == null || client.password() == null || client.password().isBlank()) {
        throw new IllegalStateException("Each synthetic client needs a username and a non-blank password");
      }
    }
  }

  public record Kafka(String topic, String group) {}

  public record Workers(boolean enabled, int batchSize) {}

  public record Client(String username, String password) {}
}
