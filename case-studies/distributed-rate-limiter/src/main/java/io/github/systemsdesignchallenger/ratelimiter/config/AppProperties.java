package io.github.systemsdesignchallenger.ratelimiter.config;

import io.github.systemsdesignchallenger.ratelimiter.domain.FailMode;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Map<String, PolicyProps> policies, List<Client> clients) {
  public AppProperties {
    if (policies == null || policies.isEmpty()) {
      throw new IllegalStateException("At least one rate-limit policy is required");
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

  public record PolicyProps(
      int capacity, long refillMilliPerSecond, int maxCost, int ttlSeconds, FailMode failMode) {}

  public record Client(String username, String password) {}
}
