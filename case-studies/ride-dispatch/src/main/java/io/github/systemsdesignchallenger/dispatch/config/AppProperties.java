package io.github.systemsdesignchallenger.dispatch.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    double radiusMeters,
    Duration locationTtl,
    Duration offerTtl,
    Duration requestTtl,
    int searchLimit,
    int sqlFallbackLimit,
    int searchBulkhead,
    Workers workers,
    List<Client> clients) {

  public AppProperties {
    if (radiusMeters < 50 || radiusMeters > 20_000) {
      throw new IllegalStateException("Radius must be between 50 and 20000 meters");
    }
    requireTtl(locationTtl, "Location TTL");
    requireTtl(offerTtl, "Offer TTL");
    requireTtl(requestTtl, "Request TTL");
    if (searchLimit < 1 || searchLimit > 50 || sqlFallbackLimit < 1 || sqlFallbackLimit > 100) {
      throw new IllegalStateException("Search limits are invalid");
    }
    if (searchBulkhead < 1 || searchBulkhead > 32) {
      throw new IllegalStateException("Search bulkhead must be between 1 and 32");
    }
    if (workers == null) {
      throw new IllegalStateException("Workers config is required");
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

  private static void requireTtl(Duration ttl, String name) {
    if (ttl == null || ttl.isZero() || ttl.isNegative() || ttl.compareTo(Duration.ofHours(1)) > 0) {
      throw new IllegalStateException(name + " must be between 1 second and 1 hour");
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Workers(boolean enabled, int cleanupDelayMs) {}

  public record Client(String username, String password, String role) {}
}
