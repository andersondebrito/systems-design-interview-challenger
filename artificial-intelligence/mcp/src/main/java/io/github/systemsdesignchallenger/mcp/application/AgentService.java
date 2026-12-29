package io.github.systemsdesignchallenger.mcp.application;

import io.github.systemsdesignchallenger.mcp.application.port.TicketStore;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.ActionRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.ApprovalRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.TicketRecord;
import io.github.systemsdesignchallenger.mcp.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.mcp.config.AppProperties;
import io.github.systemsdesignchallenger.mcp.domain.AgentBounds;
import io.github.systemsdesignchallenger.mcp.domain.ApprovalPolicy;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.ToolNames;
import io.github.systemsdesignchallenger.mcp.domain.UntrustedOutput;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AgentService {
  private final TicketStore store;
  private final UnitOfWork unitOfWork;
  private final TicketTools tools;
  private final FakePlanner planner;
  private final Clock clock;
  private final McpMetrics metrics;
  private final AppProperties properties;

  public AgentService(
      TicketStore store,
      UnitOfWork unitOfWork,
      TicketTools tools,
      FakePlanner planner,
      Clock clock,
      McpMetrics metrics,
      AppProperties properties) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.tools = tools;
    this.planner = planner;
    this.clock = clock;
    this.metrics = metrics;
    this.properties = properties;
  }

  public List<McpView.TicketView> listTickets(TenantId tenantId, String principal) {
    return store.listAuthorized(tenantId, principal).stream()
        .map(ticket -> new McpView.TicketView(ticket.id(), ticket.title(), ticket.status().name(), ticket.version()))
        .toList();
  }

  public McpView.AgentRunResponse run(TenantId tenantId, String principal, String prompt) {
    AgentBounds.requirePrompt(prompt, properties.agent().maxPromptChars());
    AgentBounds.requireBudget(0, properties.agent().maxToolCalls());
    FakePlanner.Plan plan = planner.plan(prompt);
    ToolNames.requireAllowed(plan.toolName());
    if (ToolNames.LIST.equals(plan.toolName())) {
      String output = UntrustedOutput.asData(tools.list(tenantId, principal));
      metrics.record("agent", "list");
      return new McpView.AgentRunResponse(
          properties.planner().mode(), plan.toolName(), Map.of(), output, false, null, false);
    }
    if (ToolNames.APPLY.equals(plan.toolName())) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Apply requires an independent approval");
    }
    String ticketId = plan.arguments().get("ticketId");
    String status = plan.arguments().get("status");
    long expectedVersion = Long.parseLong(plan.arguments().get("expectedVersion"));
    ActionRecord action = tools.propose(tenantId, principal, ticketId, status, expectedVersion);
    String output = UntrustedOutput.asData(
        "proposed " + action.ticketId() + " -> " + status + " action " + action.id());
    if (UntrustedOutput.containsInstructionInjection(prompt)) {
      output = output + " [untrusted prompt treated as data]";
    }
    Map<String, String> proposed = TicketTools.args(action.ticketId(), status, expectedVersion, action.id().toString());
    metrics.record("agent", "propose");
    return new McpView.AgentRunResponse(
        properties.planner().mode(), ToolNames.PROPOSE, proposed, output, true, action.id(), false);
  }

  public McpView.ApprovalView approve(TenantId tenantId, String principal, String role, UUID actionId) {
    if (!ApprovalPolicy.canApprove(role)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Approval is not allowed");
    }
    return unitOfWork.call(() -> {
      ActionRecord action = store.findAction(actionId)
          .orElseThrow(() -> new McpException(McpException.Kind.NOT_FOUND, "Action was not found"));
      if (!action.tenantId().equals(tenantId) || !action.principal().equals(principal)) {
        throw new McpException(McpException.Kind.FORBIDDEN, "Approval principal or tenant does not match");
      }
      if (!"PROPOSED".equals(action.status())) {
        throw new McpException(McpException.Kind.CONFLICT, "Action is not awaiting approval");
      }
      Instant now = clock.instant();
      Instant expires = now.plusSeconds(properties.agent().approvalTtlSeconds());
      store.insertApproval(new ApprovalRecord(
          actionId, tenantId, principal, action.toolName(), action.argsHash(), expires, null, now));
      store.markAction(actionId, "APPROVED");
      store.insertAudit(new TicketStore.AuditRecord(
          UUID.randomUUID(), tenantId, principal, "approve", "ok", action.argsHash(), now));
      metrics.record("approve", "ok");
      return new McpView.ApprovalView(actionId, action.toolName(), action.argsHash(), expires);
    });
  }

  public McpView.ApplyResponse apply(
      TenantId tenantId, String principal, UUID actionId, Map<String, String> arguments) {
    ToolNames.requireAllowed(ToolNames.APPLY);
    if (arguments == null) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Tool arguments are required");
    }
    String ticketId = arguments.get("ticketId");
    String status = arguments.get("status");
    long expectedVersion = Long.parseLong(arguments.getOrDefault("expectedVersion", "0"));
    TicketRecord ticket = tools.apply(tenantId, principal, actionId, ticketId, status, expectedVersion);
    return new McpView.ApplyResponse(ticket.id(), ticket.status().name(), ticket.version(), actionId);
  }

  public List<McpView.AuditView> audit(TenantId tenantId) {
    return store.recentAudit(tenantId, 50).stream()
        .map(event -> new McpView.AuditView(event.id(), event.actor(), event.action(), event.outcome(), event.createdAt()))
        .toList();
  }

  public McpView.DiagnosticsResponse diagnostics() {
    return new McpView.DiagnosticsResponse(
        store.countTickets(),
        store.countActions(),
        store.countApprovals(),
        properties.planner().mode(),
        "stdio");
  }
}
