package io.github.systemsdesignchallenger.analytics.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Kafka kafka, Workers workers, Ingest ingest, Windows windows, List<Client> clients) {

  public AppProperties {
    if (kafka == null || blank(kafka.topic()) || blank(kafka.group())) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (ingest == null
        || ingest.maxBatchSize() < 1
        || ingest.maxBatchSize() > 100
        || ingest.maxUnpublished() < 1
        || ingest.maxPayloadBytes() < 256
        || ingest.futureSkew() == null
        || ingest.retention() == null) {
      throw new IllegalStateException("Ingest bounds are invalid");
    }
    if (windows == null
        || windows.width() == null
        || windows.allowedLateness() == null
        || windows.maxQueryWindow() == null) {
      throw new IllegalStateException("Window settings are required");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (blank(client.username())
          || blank(client.password())
          || blank(client.role())
          || blank(client.tenant())) {
        throw new IllegalStateException("Each synthetic client needs a username, role, tenant, and a non-blank password");
      }
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Kafka(String topic, String group) {}

  public record Workers(boolean enabled, int batchSize) {}

  public record Ingest(
      int maxBatchSize, int maxUnpublished, int maxPayloadBytes, Duration futureSkew, Duration retention) {}

  public record Windows(Duration width, Duration allowedLateness, Duration maxQueryWindow) {}

  public record Client(String username, String password, String role, String tenant) {}
}
