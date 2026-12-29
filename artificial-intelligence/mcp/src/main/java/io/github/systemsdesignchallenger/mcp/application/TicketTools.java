package io.github.systemsdesignchallenger.mcp.application;

import io.github.systemsdesignchallenger.mcp.application.port.TicketStore;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.ActionRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.ApprovalRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.AuditRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.TicketRecord;
import io.github.systemsdesignchallenger.mcp.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.mcp.domain.AgentBounds;
import io.github.systemsdesignchallenger.mcp.domain.ApprovalPolicy;
import io.github.systemsdesignchallenger.mcp.domain.ArgumentNormalizer;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.TicketStatus;
import io.github.systemsdesignchallenger.mcp.domain.ToolNames;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class TicketTools {
  private final TicketStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final McpMetrics metrics;

  public TicketTools(TicketStore store, UnitOfWork unitOfWork, Clock clock, McpMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.metrics = metrics;
  }

  public String list(TenantId tenantId, String principal) {
    List<TicketRecord> tickets = store.listAuthorized(tenantId, principal);
    String body = tickets.stream()
        .map(ticket -> ticket.id() + " " + ticket.status() + " v" + ticket.version())
        .collect(Collectors.joining("; "));
    audit(tenantId, principal, ToolNames.LIST, "ok", null);
    metrics.record("list", "ok");
    return body.isBlank() ? "no authorized tickets" : body;
  }

  public ActionRecord propose(
      TenantId tenantId, String principal, String ticketId, String status, long expectedVersion) {
    ToolNames.requireAllowed(ToolNames.PROPOSE);
    String boundedTicket = AgentBounds.requireTicketId(ticketId);
    TicketStatus next = TicketStatus.parse(status);
    return unitOfWork.call(() -> {
      TicketRecord ticket = store.find(tenantId, boundedTicket)
          .orElseThrow(() -> new McpException(McpException.Kind.NOT_FOUND, "Ticket was not found"));
      if (!ApprovalPolicy.canRead(principal, ticket.acl())) {
        throw new McpException(McpException.Kind.FORBIDDEN, "Ticket is not authorized");
      }
      if (ticket.version() != expectedVersion) {
        throw new McpException(McpException.Kind.CONFLICT, "Ticket version is stale");
      }
      if (!ticket.status().canMoveTo(next)) {
        throw new McpException(McpException.Kind.INVALID_REQUEST, "Status transition is not allowed");
      }
      UUID actionId = UUID.randomUUID();
      Map<String, String> args = args(boundedTicket, next.name(), expectedVersion, actionId.toString());
      Instant now = clock.instant();
      ActionRecord action = new ActionRecord(
          actionId,
          tenantId,
          principal,
          ToolNames.APPLY,
          ArgumentNormalizer.canonicalJson(args),
          ArgumentNormalizer.hash(args),
          boundedTicket,
          expectedVersion,
          "PROPOSED",
          now);
      store.insertAction(action);
      audit(tenantId, principal, ToolNames.PROPOSE, "ok", action.argsHash());
      metrics.record("propose", "ok");
      return action;
    });
  }

  public TicketRecord apply(
      TenantId tenantId, String principal, UUID actionId, String ticketId, String status, long expectedVersion) {
    ToolNames.requireAllowed(ToolNames.APPLY);
    String boundedTicket = AgentBounds.requireTicketId(ticketId);
    TicketStatus next = TicketStatus.parse(status);
    Map<String, String> args = args(boundedTicket, next.name(), expectedVersion, actionId.toString());
    String hash = ArgumentNormalizer.hash(args);
    try {
      return unitOfWork.call(() -> {
        ActionRecord action = store.findAction(actionId)
            .orElseThrow(() -> new McpException(McpException.Kind.FORBIDDEN, "Approval is missing or expired"));
        ApprovalRecord approval = store.findApproval(actionId)
            .orElseThrow(() -> new McpException(McpException.Kind.FORBIDDEN, "Approval is missing or expired"));
        Instant now = clock.instant();
        ApprovalPolicy.requireMatch(
            action.toolName(),
            action.argsHash(),
            action.principal(),
            ToolNames.APPLY,
            hash,
            principal,
            approval.expiresAt(),
            approval.usedAt(),
            now);
        ApprovalPolicy.requireMatch(
            approval.toolName(),
            approval.argsHash(),
            approval.principal(),
            ToolNames.APPLY,
            hash,
            principal,
            approval.expiresAt(),
            approval.usedAt(),
            now);
        if (!action.tenantId().equals(tenantId) || !approval.tenantId().equals(tenantId)) {
          throw new McpException(McpException.Kind.FORBIDDEN, "Approval tenant does not match");
        }
        if (!action.ticketId().equals(boundedTicket) || action.expectedVersion() != expectedVersion) {
          throw new McpException(McpException.Kind.FORBIDDEN, "Approval does not match the exact action");
        }
        TicketRecord ticket = store.find(tenantId, boundedTicket)
            .orElseThrow(() -> new McpException(McpException.Kind.NOT_FOUND, "Ticket was not found"));
        if (!ApprovalPolicy.canRead(principal, ticket.acl())) {
          throw new McpException(McpException.Kind.FORBIDDEN, "Ticket is not authorized");
        }
        if (!store.consumeApproval(actionId, now)) {
          throw new McpException(McpException.Kind.CONFLICT, "Approval was already used");
        }
        if (!store.applyStatus(tenantId, boundedTicket, next, expectedVersion, now)) {
          throw new McpException(McpException.Kind.CONFLICT, "Ticket version is stale");
        }
        store.markAction(actionId, "APPLIED");
        audit(tenantId, principal, ToolNames.APPLY, "ok", hash);
        metrics.record("apply", "ok");
        return store.find(tenantId, boundedTicket).orElseThrow();
      });
    } catch (McpException ex) {
      audit(tenantId, principal, ToolNames.APPLY, ex.kind().name().toLowerCase(), hash);
      metrics.record("apply", ex.kind().name().toLowerCase());
      throw ex;
    }
  }

  public static Map<String, String> args(String ticketId, String status, long expectedVersion, String actionId) {
    Map<String, String> args = new LinkedHashMap<>();
    args.put("ticketId", ticketId);
    args.put("status", status);
    args.put("expectedVersion", Long.toString(expectedVersion));
    if (actionId != null) {
      args.put("actionId", actionId);
    }
    return args;
  }

  private void audit(TenantId tenantId, String actor, String action, String outcome, String argsHash) {
    store.insertAudit(new AuditRecord(
        UUID.randomUUID(), tenantId, actor, action, outcome, argsHash, clock.instant()));
  }
}
