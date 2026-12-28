package io.github.systemsdesignchallenger.search.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Kafka kafka, Workers workers, Search search, OpenSearch opensearch, List<Client> clients) {

  public AppProperties {
    if (kafka == null || blank(kafka.topic()) || blank(kafka.group())) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (search == null || blank(search.pitKeepAlive()) || search.maxAttempts() < 1 || search.maxAttempts() > 8) {
      throw new IllegalStateException("Search bounds are invalid");
    }
    if (opensearch == null || blank(opensearch.host()) || opensearch.port() < 1 || blank(opensearch.alias())) {
      throw new IllegalStateException("OpenSearch settings are required");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (blank(client.username()) || blank(client.password()) || blank(client.role()) || blank(client.tenant())) {
        throw new IllegalStateException("Each synthetic client needs a username, role, tenant, and a non-blank password");
      }
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Kafka(String topic, String group) {}

  public record Workers(boolean enabled, int batchSize) {}

  public record Search(String pitKeepAlive, int maxAttempts) {}

  public record OpenSearch(String host, int port, String scheme, String alias) {}

  public record Client(String username, String password, String role, String tenant) {}
}
