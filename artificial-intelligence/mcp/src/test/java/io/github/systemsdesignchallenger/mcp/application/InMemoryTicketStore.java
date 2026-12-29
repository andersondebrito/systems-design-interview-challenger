package io.github.systemsdesignchallenger.mcp.application;

import io.github.systemsdesignchallenger.mcp.application.port.TicketStore;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.TicketStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryTicketStore implements TicketStore {
  private final Map<String, TicketRecord> tickets = new ConcurrentHashMap<>();
  private final Map<UUID, ActionRecord> actions = new ConcurrentHashMap<>();
  private final Map<UUID, ApprovalRecord> approvals = new ConcurrentHashMap<>();
  private final List<AuditRecord> audits = new ArrayList<>();

  InMemoryTicketStore() {
    tickets.put(key("tenant-north", "north-1"), new TicketRecord(
        TenantId.parse("tenant-north"),
        "north-1",
        "Synthetic north ticket",
        TicketStatus.OPEN,
        1,
        List.of("admin-north", "owner-north", "reader-north")));
    tickets.put(key("tenant-north", "north-secret"), new TicketRecord(
        TenantId.parse("tenant-north"),
        "north-secret",
        "Synthetic north private ticket",
        TicketStatus.OPEN,
        1,
        List.of("admin-north")));
    tickets.put(key("tenant-south", "south-1"), new TicketRecord(
        TenantId.parse("tenant-south"),
        "south-1",
        "Synthetic south ticket",
        TicketStatus.OPEN,
        1,
        List.of("admin-south", "reader-south")));
  }

  @Override
  public List<TicketRecord> listAuthorized(TenantId tenantId, String principal) {
    return tickets.values().stream()
        .filter(ticket -> ticket.tenantId().equals(tenantId) && ticket.acl().contains(principal))
        .toList();
  }

  @Override
  public Optional<TicketRecord> find(TenantId tenantId, String ticketId) {
    return Optional.ofNullable(tickets.get(key(tenantId.value(), ticketId)));
  }

  @Override
  public synchronized boolean applyStatus(
      TenantId tenantId, String ticketId, TicketStatus next, long expectedVersion, Instant updatedAt) {
    TicketRecord current = tickets.get(key(tenantId.value(), ticketId));
    if (current == null || current.version() != expectedVersion) {
      return false;
    }
    tickets.put(key(tenantId.value(), ticketId), new TicketRecord(
        current.tenantId(), current.id(), current.title(), next, current.version() + 1, current.acl()));
    return true;
  }

  @Override
  public void insertAction(ActionRecord action) {
    actions.put(action.id(), action);
  }

  @Override
  public Optional<ActionRecord> findAction(UUID actionId) {
    return Optional.ofNullable(actions.get(actionId));
  }

  @Override
  public void markAction(UUID actionId, String status) {
    ActionRecord current = actions.get(actionId);
    if (current != null) {
      actions.put(actionId, new ActionRecord(
          current.id(),
          current.tenantId(),
          current.principal(),
          current.toolName(),
          current.argsJson(),
          current.argsHash(),
          current.ticketId(),
          current.expectedVersion(),
          status,
          current.createdAt()));
    }
  }

  @Override
  public void insertApproval(ApprovalRecord approval) {
    approvals.put(approval.actionId(), approval);
  }

  @Override
  public Optional<ApprovalRecord> findApproval(UUID actionId) {
    return Optional.ofNullable(approvals.get(actionId));
  }

  @Override
  public synchronized boolean consumeApproval(UUID actionId, Instant usedAt) {
    ApprovalRecord current = approvals.get(actionId);
    if (current == null || current.usedAt() != null || !usedAt.isBefore(current.expiresAt())) {
      return false;
    }
    approvals.put(actionId, new ApprovalRecord(
        current.actionId(),
        current.tenantId(),
        current.principal(),
        current.toolName(),
        current.argsHash(),
        current.expiresAt(),
        usedAt,
        current.createdAt()));
    return true;
  }

  @Override
  public synchronized void insertAudit(AuditRecord audit) {
    audits.add(audit);
  }

  @Override
  public synchronized List<AuditRecord> recentAudit(TenantId tenantId, int limit) {
    return audits.stream().filter(audit -> audit.tenantId().equals(tenantId)).limit(limit).toList();
  }

  @Override
  public int countTickets() {
    return tickets.size();
  }

  @Override
  public int countActions() {
    return actions.size();
  }

  @Override
  public int countApprovals() {
    return approvals.size();
  }

  void revoke(String tenant, String ticketId, List<String> acl) {
    TicketRecord current = tickets.get(key(tenant, ticketId));
    tickets.put(key(tenant, ticketId), new TicketRecord(
        current.tenantId(), current.id(), current.title(), current.status(), current.version(), acl));
  }

  private static String key(String tenant, String ticketId) {
    return tenant + "/" + ticketId;
  }
}
