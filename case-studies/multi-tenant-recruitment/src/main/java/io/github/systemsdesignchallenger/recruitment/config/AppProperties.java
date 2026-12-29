package io.github.systemsdesignchallenger.recruitment.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Kafka kafka, Workers workers, Quota quota, Retention retention, List<Client> clients) {

  public AppProperties {
    if (kafka == null || blank(kafka.topic()) || blank(kafka.group())) {
      throw new IllegalStateException("Kafka topic and group are required");
    }
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (quota == null || quota.maxApplicationsPerTenant() < 1 || quota.maxApplicationsPerTenant() > 1000) {
      throw new IllegalStateException("Tenant application quota must be between 1 and 1000");
    }
    if (retention == null
        || retention.rejectedAfter() == null
        || retention.rejectedAfter().isZero()
        || retention.rejectedAfter().isNegative()
        || retention.rejectedAfter().compareTo(Duration.ofDays(3650)) > 0) {
      throw new IllegalStateException("Rejected retention must be between 1 second and 3650 days");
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

  public record Quota(int maxApplicationsPerTenant) {}

  public record Retention(Duration rejectedAfter) {}

  public record Client(String username, String password, String role) {}
}
