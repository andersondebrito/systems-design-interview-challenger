package io.github.systemsdesignchallenger.mcp.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Planner planner, Agent agent, Mcp mcp, List<Client> clients) {
  public AppProperties {
    if (planner == null || blank(planner.mode())) {
      throw new IllegalStateException("Planner settings are required");
    }
    if (agent == null || agent.maxPromptChars() < 16 || agent.maxToolCalls() < 1 || agent.approvalTtlSeconds() < 1) {
      throw new IllegalStateException("Agent bounds are invalid");
    }
    if (mcp == null || blank(mcp.mode())) {
      throw new IllegalStateException("MCP mode is required");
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

  public record Planner(String mode) {}

  public record Agent(int maxPromptChars, int maxToolCalls, int approvalTtlSeconds) {}

  public record Mcp(String mode, String principal, String tenant, String role) {}

  public record Client(String username, String password, String role, String tenant) {}
}
