package io.github.systemsdesignchallenger.feed.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Kafka kafka, Workers workers, Fanout fanout, Cache cache, List<Client> clients) {

  public AppProperties {
    if (kafka == null || blank(kafka.topic()) || blank(kafka.group())) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (fanout == null || fanout.celebrityThreshold() < 1 || fanout.batchSize() < 1 || fanout.batchSize() > 100) {
      throw new IllegalStateException("Fan-out threshold and batch size are invalid");
    }
    if (cache == null || cache.ttlSeconds() < 1 || cache.maxPageSize() < 1 || cache.maxPageSize() > 50) {
      throw new IllegalStateException("Cache bounds are invalid");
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

  public record Fanout(int celebrityThreshold, int batchSize) {}

  public record Cache(int ttlSeconds, int maxPageSize) {}

  public record Client(String username, String password, String role) {}
}
