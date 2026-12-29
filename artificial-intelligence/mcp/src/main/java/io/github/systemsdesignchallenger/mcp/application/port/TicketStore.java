package io.github.systemsdesignchallenger.mcp.application.port;

import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.TicketStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketStore {
  List<TicketRecord> listAuthorized(TenantId tenantId, String principal);

  Optional<TicketRecord> find(TenantId tenantId, String ticketId);

  boolean applyStatus(TenantId tenantId, String ticketId, TicketStatus next, long expectedVersion, Instant updatedAt);

  void insertAction(ActionRecord action);

  Optional<ActionRecord> findAction(UUID actionId);

  void markAction(UUID actionId, String status);

  void insertApproval(ApprovalRecord approval);

  Optional<ApprovalRecord> findApproval(UUID actionId);

  boolean consumeApproval(UUID actionId, Instant usedAt);

  void insertAudit(AuditRecord audit);

  List<AuditRecord> recentAudit(TenantId tenantId, int limit);

  int countTickets();

  int countActions();

  int countApprovals();

  record TicketRecord(
      TenantId tenantId,
      String id,
      String title,
      TicketStatus status,
      long version,
      List<String> acl) {}

  record ActionRecord(
      UUID id,
      TenantId tenantId,
      String principal,
      String toolName,
      String argsJson,
      String argsHash,
      String ticketId,
      long expectedVersion,
      String status,
      Instant createdAt) {}

  record ApprovalRecord(
      UUID actionId,
      TenantId tenantId,
      String principal,
      String toolName,
      String argsHash,
      Instant expiresAt,
      Instant usedAt,
      Instant createdAt) {}

  record AuditRecord(
      UUID id,
      TenantId tenantId,
      String actor,
      String action,
      String outcome,
      String argsHash,
      Instant createdAt) {}
}
