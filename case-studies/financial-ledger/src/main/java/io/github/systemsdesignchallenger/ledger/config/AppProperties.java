package io.github.systemsdesignchallenger.ledger.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(List<Client> clients) {
  public AppProperties {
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

  public record Client(String username, String password, String role) {}
}
