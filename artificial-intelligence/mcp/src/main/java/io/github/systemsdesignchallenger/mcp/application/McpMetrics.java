package io.github.systemsdesignchallenger.mcp.application;

public interface McpMetrics {
  void record(String action, String outcome);
}
