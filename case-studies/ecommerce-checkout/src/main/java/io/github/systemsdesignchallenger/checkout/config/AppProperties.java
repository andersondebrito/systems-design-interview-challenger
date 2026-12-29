package io.github.systemsdesignchallenger.checkout.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Duration paymentTimeout, Kafka kafka, Workers workers, List<Client> clients) {

  public AppProperties {
    if (paymentTimeout == null || paymentTimeout.isZero() || paymentTimeout.isNegative()
        || paymentTimeout.compareTo(Duration.ofMinutes(5)) > 0) {
      throw new IllegalStateException("Payment timeout must be between 1 second and 5 minutes");
    }
    if (kafka == null || blank(kafka.topic()) || blank(kafka.group())) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (blank(client.username()) || blank(client.password()) || blank(client.role())) {
        throw new IllegalStateException("Each synthetic client needs a username, role, and a non-blank password");
      }
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Kafka(String topic, String group) {}

  public record Workers(boolean enabled, int batchSize) {}

  public record Client(String username, String password, String role) {}
}
