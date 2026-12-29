package io.github.systemsdesignchallenger.mcp.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class McpView {
  private McpView() {}

  public record TicketView(String id, String title, String status, long version) {}

  public record AgentRunResponse(
      String planner,
      String toolName,
      Map<String, String> proposedArguments,
      String toolOutput,
      boolean approvalRequired,
      UUID actionId,
      boolean abstained) {}

  public record ApprovalView(UUID actionId, String toolName, String argsHash, Instant expiresAt) {}

  public record ApplyResponse(String ticketId, String status, long version, UUID actionId) {}

  public record AuditView(UUID id, String actor, String action, String outcome, Instant createdAt) {}

  public record DiagnosticsResponse(int tickets, int actions, int approvals, String planner, String mcpTransport) {}
}
